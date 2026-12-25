package com.monindo.protocol.modbus.codec;

import com.monindo.protocol.modbus.DecodeException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * Finds ASCII frames in a byte stream. A {@code ':'} always starts a new frame. It keeps at most the characters of
 * one frame.
 *
 * <p>The time limit between two characters belongs to the caller, which calls {@link #reset()} when it expires.
 *
 * <p>Not thread-safe: one reader uses one decoder.
 */
public final class AsciiDecoder {

    /** The characters of the longest frame without {@code ':'}, CR and LF. */
    private static final int CHARACTERS_MAX = Limits.ASCII_ADU_MAX - 3;

    private final byte[] buffer = new byte[CHARACTERS_MAX + 1];
    private int size;
    private boolean inFrame;
    private long errors;
    private long wrongChecks;
    private long noise;
    private int end = '\n';

    /** Creates a decoder. */
    public AsciiDecoder() {
    }

    /**
     * Takes received bytes.
     *
     * @param data   the array
     * @param offset the first byte
     * @param length the number of bytes
     * @return the valid frames that are now complete, in order
     */
    public List<SerialFrame> accept(byte[] data, int offset, int length) {
        Objects.checkFromIndexSize(offset, length, data.length);
        List<SerialFrame> frames = new ArrayList<>();
        for (int i = offset; i < offset + length; i++) {
            byte c = data[i];
            if (c == ':') {
                reset();
                inFrame = true;
            } else if (!inFrame) {
                // The end of a frame that was discarded is not noise.
                noise += c == '\r' || (c & 0xFF) == end ? 0 : 1;
            } else if ((c & 0xFF) == end) {
                complete(frames);
            } else if (size == buffer.length) {
                errors++;
                inFrame = false;
                size = 0;
            } else {
                buffer[size++] = c;
            }
        }
        return frames;
    }

    /** Discards a frame that is not complete and counts it as an error. */
    public void reset() {
        if (inFrame) {
            errors++;
        }
        inFrame = false;
        size = 0;
    }

    /**
     * Changes the character that ends a frame, as diagnostics sub-function 03 does.
     *
     * @param delimiter a byte other than {@code ':'}, CR and the hexadecimal characters
     */
    public void endDelimiter(int delimiter) {
        end = requireDelimiter(delimiter);
    }

    /**
     * Checks a candidate for the end character.
     *
     * @param delimiter the byte
     * @return the same value
     * @throws IllegalArgumentException if it is {@code ':'}, CR, a hexadecimal character or not a byte
     */
    public static int requireDelimiter(int delimiter) {
        if (delimiter < 0 || delimiter > 0xFF || delimiter == ':' || delimiter == '\r'
                || Character.digit(delimiter, 16) >= 0) {
            throw new IllegalArgumentException("delimiter not permitted: " + delimiter);
        }
        return delimiter;
    }

    /**
     * Tells if a frame started and did not end.
     *
     * @return {@code true} inside a frame
     */
    public boolean inFrame() {
        return inFrame;
    }

    /**
     * Counts the frames that were discarded.
     *
     * @return the count
     */
    public long errors() {
        return errors;
    }

    /**
     * Counts the complete frames whose LRC is wrong. It is a part of {@link #errors()}.
     *
     * @return the count
     */
    public long wrongChecks() {
        return wrongChecks;
    }

    /**
     * Counts the characters outside a frame.
     *
     * @return the count
     */
    public long noise() {
        return noise;
    }

    private void complete(List<SerialFrame> frames) {
        inFrame = false;
        if (size == 0 || buffer[size - 1] != '\r') {
            errors++;
        } else {
            byte[] characters = Arrays.copyOf(buffer, size - 1);
            try {
                frames.add(AsciiFramer.content(characters, characters));
            } catch (DecodeException e) {
                errors++;
                wrongChecks += e.reason() == DecodeException.Reason.BAD_CHECKSUM ? 1 : 0;
            }
        }
        size = 0;
    }
}
