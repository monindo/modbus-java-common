package com.monindo.protocol.modbus.codec;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * Finds RTU frames in a byte stream. It does not depend on the silences between frames: it takes the expected length
 * from the function code and checks the CRC. When a check fails, it drops one byte and tries again. It keeps at most
 * one frame of {@value Limits#RTU_ADU_MAX} bytes.
 *
 * <p>A frame whose length the content does not give (for example an unknown function code) ends at
 * {@link #endOfFrame()}, which the caller calls when it sees the silence of the line. While the decoder searches for
 * the next frame after an error, it does not wait for such a frame: it looks for a frame with a known length.
 *
 * <p>Data must not become a command. The decoder never takes a frame from inside a frame that is still arriving, or
 * from wholly inside a frame whose CRC failed. The price is that a frame which noise hides this way is lost.
 *
 * <p>Not thread-safe: one reader uses one decoder.
 */
public final class RtuDecoder {

    /** Which side of the dialogue the stream carries. The lengths differ. */
    public enum Direction {
        /** Frames that a master sends. */
        REQUEST,
        /** Frames that a slave sends. */
        RESPONSE
    }

    private static final int NEED_MORE = -1;
    private static final int UNKNOWN = -2;
    private static final int IMPOSSIBLE = -3;

    private final Direction direction;
    private final byte[] buffer = new byte[Limits.RTU_ADU_MAX];
    private int size;
    /** Set after an error, until a frame or a silence: the head of the buffer is not trusted. */
    private boolean searching;
    private boolean errorCounted;
    /** The number of buffered bytes that belong to a frame whose CRC failed. */
    private int distrusted;
    private long checksumErrors;
    private long wrongChecks;
    private long discardedBytes;

    /**
     * Creates a decoder.
     *
     * @param direction the side that the stream carries
     */
    public RtuDecoder(Direction direction) {
        this.direction = Objects.requireNonNull(direction, "direction");
    }

    /**
     * Takes received bytes.
     *
     * @param data   the array
     * @param offset the first byte
     * @param length the number of bytes
     * @return the frames that are now complete, in order
     */
    public List<SerialFrame> accept(byte[] data, int offset, int length) {
        Objects.checkFromIndexSize(offset, length, data.length);
        List<SerialFrame> frames = new ArrayList<>();
        for (int i = offset; i < offset + length; i++) {
            if (size == buffer.length) {
                skip();
            }
            buffer[size++] = data[i];
            extract(frames);
        }
        return frames;
    }

    /**
     * Ends the current frame because the line is silent. The buffered bytes are accepted only as a whole: a part of a
     * frame is discarded, and the decoder never takes a shorter frame from the end of it.
     *
     * @return the last frame, if the buffered bytes are one
     */
    public List<SerialFrame> endOfFrame() {
        List<SerialFrame> frames = new ArrayList<>();
        if (size >= Limits.RTU_ADU_MIN && size > distrusted && (buffer[0] & 0xFF) <= Limits.SERIAL_ADDRESS_MAX) {
            int expected = expectedLength(0, size);
            if ((expected == size || expected == UNKNOWN) && RtuFramer.crcMatches(buffer, 0, size)) {
                frames.add(frame(size));
                size = 0;
            }
        }
        if (size > 0) {
            if (!errorCounted) {
                checksumErrors++;
                int expected = size < Limits.RTU_ADU_MIN ? NEED_MORE : expectedLength(0, size);
                if (expected == size || expected == UNKNOWN) {
                    wrongChecks++;
                }
            }
            discardedBytes += size;
        }
        clear();
        return frames;
    }

    /** Drops the buffered bytes, for example before a master sends a request. */
    public void reset() {
        discardedBytes += size;
        clear();
    }

    /**
     * Gives the number of bytes that wait for the rest of their frame.
     *
     * @return the count
     */
    public int buffered() {
        return size;
    }

    /**
     * Counts the frames that failed: wrong CRC, or incomplete at the end of a frame.
     *
     * @return the count
     */
    public long checksumErrors() {
        return checksumErrors;
    }

    /**
     * Counts the complete frames whose CRC is wrong. It is a part of {@link #checksumErrors()}.
     *
     * @return the count
     */
    public long wrongChecks() {
        return wrongChecks;
    }

    /**
     * Counts the bytes that belong to no frame.
     *
     * @return the count
     */
    public long discardedBytes() {
        return discardedBytes;
    }

    private void extract(List<SerialFrame> frames) {
        while (size > 0) {
            if ((buffer[0] & 0xFF) > Limits.SERIAL_ADDRESS_MAX) {
                skip();
                continue;
            }
            int expected = expectedLength(0, size);
            if (expected == IMPOSSIBLE || expected == UNKNOWN && searching
                    || expected > 0 && expected <= distrusted && size >= expected) {
                skip();
            } else if (expected == NEED_MORE || expected == UNKNOWN || size < expected) {
                return;
            } else if (RtuFramer.crcMatches(buffer, 0, expected)) {
                frames.add(frame(expected));
                remove(expected);
                searching = false;
                errorCounted = false;
            } else {
                if (!errorCounted) {
                    checksumErrors++;
                    wrongChecks++;
                    errorCounted = true;
                    distrusted = expected;
                }
                skip();
            }
        }
    }

    private SerialFrame frame(int length) {
        return RtuFramer.decode(Arrays.copyOf(buffer, length));
    }

    /** Drops the first byte and starts to search. */
    private void skip() {
        searching = true;
        discardedBytes++;
        remove(1);
    }

    private void clear() {
        size = 0;
        searching = false;
        errorCounted = false;
        distrusted = 0;
    }

    private void remove(int count) {
        System.arraycopy(buffer, count, buffer, 0, size - count);
        size -= count;
        distrusted = Math.max(0, distrusted - count);
    }

    /** The length of the frame that starts at {@code from}, or a negative marker. */
    private int expectedLength(int from, int available) {
        if (available < 2) {
            return NEED_MORE;
        }
        int function = buffer[from + 1] & 0xFF;
        int length = direction == Direction.REQUEST
                ? requestLength(from, available, function)
                : responseLength(from, available, function);
        return length > Limits.RTU_ADU_MAX ? IMPOSSIBLE : length;
    }

    private int requestLength(int from, int available, int function) {
        return switch (function) {
            case 1, 2, 3, 4, 5, 6 -> 8;
            case 7, 11, 12, 17 -> 4;
            case 8 -> diagnosticsLength(from, available);
            case 15, 16 -> counted(from, available, 6, 9);
            case 20, 21 -> counted(from, available, 2, 5);
            case 22 -> 10;
            case 23 -> counted(from, available, 10, 13);
            case 24 -> 6;
            case 43 -> {
                if (available < 3) {
                    yield NEED_MORE;
                }
                yield (buffer[from + 2] & 0xFF) == PduCodec.MEI_DEVICE_IDENTIFICATION ? 7 : UNKNOWN;
            }
            default -> UNKNOWN;
        };
    }

    private int responseLength(int from, int available, int function) {
        if (function > 0x80) {
            return 5;
        }
        return switch (function) {
            case 1, 2, 3, 4, 12, 17, 20, 21, 23 -> counted(from, available, 2, 5);
            case 5, 6, 11, 15, 16 -> 8;
            case 7 -> 5;
            case 8 -> diagnosticsLength(from, available);
            case 22 -> 10;
            case 24 -> available < 4 ? NEED_MORE
                    : ((buffer[from + 2] & 0xFF) << 8 | buffer[from + 3] & 0xFF) + 6;
            case 43 -> identificationLength(from, available);
            default -> UNKNOWN;
        };
    }

    /** Sub-function 00 carries any number of data bytes; the others carry two. */
    private int diagnosticsLength(int from, int available) {
        if (available < 4) {
            return NEED_MORE;
        }
        return buffer[from + 2] == 0 && buffer[from + 3] == 0 ? UNKNOWN : 8;
    }

    /** A byte count at {@code at}, plus {@code fixed} other bytes. */
    private int counted(int from, int available, int at, int fixed) {
        return available <= at ? NEED_MORE : (buffer[from + at] & 0xFF) + fixed;
    }

    private int identificationLength(int from, int available) {
        if (available < 3) {
            return NEED_MORE;
        }
        if ((buffer[from + 2] & 0xFF) != PduCodec.MEI_DEVICE_IDENTIFICATION) {
            return UNKNOWN;
        }
        if (available < 8) {
            return NEED_MORE;
        }
        int objects = buffer[from + 7] & 0xFF;
        int end = 8;
        for (int i = 0; i < objects; i++) {
            if (end + 2 > Limits.RTU_ADU_MAX) {
                return IMPOSSIBLE;
            }
            if (available < end + 2) {
                return NEED_MORE;
            }
            end += 2 + (buffer[from + end + 1] & 0xFF);
        }
        return end + 2;
    }
}
