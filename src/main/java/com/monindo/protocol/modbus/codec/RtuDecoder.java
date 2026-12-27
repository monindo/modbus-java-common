package com.monindo.protocol.modbus.codec;

import com.monindo.protocol.modbus.UnitId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Set;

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
 * <h2 id="shared">A slave on a shared line</h2>
 * A slave also receives the responses of the other slaves of its line. A response has another layout than a request,
 * and its data must not become a command either. The decoder of {@link #ofSlave(Set)} follows the dialogue of the
 * line:
 * <ul>
 *   <li>After a request to another slave, it expects the response of that slave. It takes this response as one frame
 *       and does not give it: see {@link #passedResponses()}.</li>
 *   <li>A slave that does not answer gets a request again. The decoder knows such a request from the awaited
 *       response by its content: the byte count that the response must have, or a request that is longer than its
 *       response. It never takes a short frame from the start of a longer one.</li>
 *   <li>A frame for another slave that is not a valid request can be a response whose request was lost. The decoder
 *       then tries the layout of a response.</li>
 *   <li>A frame for one of its own addresses is always a request: this side sends the responses of these
 *       addresses.</li>
 * </ul>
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
    private static final int NOBODY = -1;
    private static final int EXCEPTION_FLAG = 0x80;
    private static final Direction[] NO_LAYOUT = {};
    private static final Direction[] REQUEST_ONLY = {Direction.REQUEST};
    private static final Direction[] RESPONSE_ONLY = {Direction.RESPONSE};
    private static final Direction[] REQUEST_FIRST = {Direction.REQUEST, Direction.RESPONSE};
    private static final Direction[] RESPONSE_FIRST = {Direction.RESPONSE, Direction.REQUEST};

    private final Direction direction;
    /** By address: {@code true} for a slave of this side. {@code null} if the other slaves are not followed. */
    private final boolean[] own;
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
    private long passedResponses;
    /** The other slave whose response can come next, or {@link #NOBODY}, and the function of its request. */
    private int answering = NOBODY;
    private int asked;
    /** The byte count that this response must have. No response has it if the request does not tell it. */
    private int count;

    /**
     * Creates a decoder for a stream that carries one side of the dialogue only.
     *
     * @param direction the side that the stream carries
     */
    public RtuDecoder(Direction direction) {
        this.direction = Objects.requireNonNull(direction, "direction");
        this.own = null;
    }

    private RtuDecoder(boolean[] own) {
        this.direction = Direction.REQUEST;
        this.own = own;
    }

    /**
     * Creates the decoder of a slave, for a line that other slaves can share: see
     * {@linkplain ##shared A slave on a shared line}. It gives the requests of the master, for all addresses.
     *
     * @param units the slave addresses of this side, 1 to 247: their responses never come from the line
     * @return the decoder
     * @throws IllegalArgumentException if a unit is not a slave address
     */
    public static RtuDecoder ofSlave(Set<UnitId> units) {
        boolean[] own = new boolean[Limits.SERIAL_ADDRESS_MAX + 1];
        for (UnitId unit : units) {
            if (!unit.isSerialSlave()) {
                throw new IllegalArgumentException("not a slave address: " + unit.value());
            }
            own[unit.value()] = true;
        }
        return new RtuDecoder(own);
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
        boolean awaited = size >= 2 && awaited();
        // All the bytes are here: the order of the layouts decides only who the frame is from.
        Direction[] layouts = size < Limits.RTU_ADU_MIN ? NO_LAYOUT : awaited ? RESPONSE_FIRST : layouts();
        if (size > distrusted && layouts.length > 0 && (buffer[0] & 0xFF) <= Limits.SERIAL_ADDRESS_MAX
                && RtuFramer.crcMatches(buffer, 0, size)) {
            // The layout that gives this length comes before a layout that gives none.
            Direction layout = whole(layouts, size);
            if (layout == null) {
                layout = whole(layouts, UNKNOWN);
            }
            if (layout != null) {
                take(layout, size, frames);
            }
        }
        if (size > 0) {
            if (!errorCounted) {
                checksumErrors++;
                if (whole(layouts, size) != null || whole(layouts, UNKNOWN) != null) {
                    wrongChecks++;
                }
            }
            discardedBytes += size;
            if (awaited) {
                answering = NOBODY;
            }
        }
        clear();
        return frames;
    }

    /** The first layout for which the buffered bytes have this length, or {@code null}. */
    private Direction whole(Direction[] layouts, int length) {
        for (Direction layout : layouts) {
            if (expectedLength(layout) == length) {
                return layout;
            }
        }
        return null;
    }

    /** Drops the buffered bytes, for example before a master sends a request. */
    public void reset() {
        discardedBytes += size;
        answering = NOBODY;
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

    /**
     * Counts the responses of other slaves that passed on a shared line. The decoder does not give them.
     *
     * @return the count; always 0 unless the decoder comes from {@link #ofSlave(Set)}
     */
    public long passedResponses() {
        return passedResponses;
    }

    private void extract(List<SerialFrame> frames) {
        while (size > 0) {
            if ((buffer[0] & 0xFF) > Limits.SERIAL_ADDRESS_MAX) {
                skip();
                continue;
            }
            if (size < 2) {
                return;
            }
            // A layout is tried only when the layouts before it failed: a short frame of a later layout is never taken
            // from the start of a longer frame of an earlier one.
            int inside = distrusted;
            int failed = 0;
            boolean wait = false;
            boolean taken = false;
            boolean noLength = false;
            Direction[] layouts = layouts();
            for (int i = 0; i < layouts.length && !wait && !taken; i++) {
                int expected = expectedLength(layouts[i]);
                if (expected == UNKNOWN) {
                    noLength |= i == 0;
                } else if (expected == NEED_MORE || expected > inside && size < expected) {
                    wait = true;
                } else if (expected > inside && RtuFramer.crcMatches(buffer, 0, expected)) {
                    take(layouts[i], expected, frames);
                    taken = true;
                } else if (expected > inside) {
                    failed = expected;
                    inside = expected;
                }
            }
            if (taken) {
                continue;
            }
            if (wait || noLength && !searching) {
                // More bytes can complete the frame, or only the silence of the line ends it.
                return;
            }
            if (failed > 0 && !errorCounted) {
                checksumErrors++;
                wrongChecks++;
                errorCounted = true;
                distrusted = failed;
            }
            if (awaited()) {
                // The dialogue with this slave is lost: its next frame is a frame like any other.
                answering = NOBODY;
            }
            skip();
        }
    }

    /**
     * The layouts that the frame at the head of the buffer can have, the most probable first. The buffer holds at
     * least the address and the function code.
     */
    private Direction[] layouts() {
        int address = buffer[0] & 0xFF;
        if (own == null || address == 0 || address > Limits.SERIAL_ADDRESS_MAX || own[address]) {
            return direction == Direction.REQUEST ? REQUEST_ONLY : RESPONSE_ONLY;
        }
        return awaited() && !requestAgain() ? RESPONSE_FIRST : REQUEST_FIRST;
    }

    /** Tells if the frame at the head of the buffer can be the response that the decoder expects. */
    private boolean awaited() {
        int function = buffer[1] & 0xFF;
        return (buffer[0] & 0xFF) == answering && (function == asked || function == (asked | EXCEPTION_FLAG));
    }

    /**
     * Tells if the content of an awaited frame shows a request and not the response: the same request can come again
     * when the slave did not answer. The longer layout must come first, because a short frame is never taken from
     * the start of a longer one.
     */
    private boolean requestAgain() {
        int function = buffer[1] & 0xFF;
        return switch (function) {
            // The byte count of the response comes from the quantity of the request.
            case 1, 2, 3, 4 -> size > 2 && (buffer[2] & 0xFF) != count;
            // The response has 8 bytes. A request is longer, and its byte count agrees with its quantity.
            case 15 -> size < 7 || (buffer[6] & 0xFF) == (word(4) + 7) / 8;
            case 16 -> size < 7 || (buffer[6] & 0xFF) == 2 * word(4);
            case 23 -> size < 11 || (buffer[2] & 0xFF) != count
                    || (buffer[10] & 0xFF) == 2 * word(8) && (buffer[10] & 0xFF) + 8 > count;
            default -> false;
        };
    }

    private int word(int at) {
        return (buffer[at] & 0xFF) << 8 | buffer[at + 1] & 0xFF;
    }

    /** Takes the first {@code length} bytes as a frame of this layout. The CRC is good. */
    private void take(Direction layout, int length, List<SerialFrame> frames) {
        SerialFrame frame = RtuFramer.decode(Arrays.copyOf(buffer, length));
        if (layout == direction) {
            frames.add(frame);
            if (own != null) {
                // The response of another slave follows its request. Nobody answers a broadcast.
                int address = frame.address().value();
                answering = address == 0 || own[address] ? NOBODY : address;
                asked = buffer[1] & 0xFF;
                int quantity = length >= 6 ? word(4) : -1;
                count = switch (asked) {
                    case 1, 2 -> (quantity + 7) / 8;
                    case 3, 4, 23 -> 2 * quantity;
                    default -> -1;
                };
            }
        } else {
            passedResponses++;
            if (frame.address().value() == answering) {
                answering = NOBODY;
            }
        }
        remove(length);
        searching = false;
        errorCounted = false;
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

    /**
     * The length that a layout gives to the frame at the head of the buffer, or a negative marker. The buffer holds
     * at least the address and the function code.
     */
    private int expectedLength(Direction layout) {
        int function = buffer[1] & 0xFF;
        int length = layout == Direction.REQUEST
                ? requestLength(0, size, function)
                : responseLength(0, size, function);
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
