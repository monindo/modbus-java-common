package com.monindo.protocol.modbus.codec;

import com.monindo.protocol.modbus.DataBytes;
import com.monindo.protocol.modbus.DecodeException;
import com.monindo.protocol.modbus.DecodeException.Reason;
import com.monindo.protocol.modbus.UnitId;
import java.util.Arrays;

/**
 * ASCII frames: {@code ':'}, two hexadecimal characters (0-9, A-F) for each byte of address, PDU and LRC, then CR
 * LF. {@link AsciiDecoder} finds the frames in a stream.
 */
public final class AsciiFramer {

    private static final char[] HEX = "0123456789ABCDEF".toCharArray();

    private AsciiFramer() {
    }

    /**
     * Encodes a frame.
     *
     * @param address 0 to 247
     * @param pdu     1 to 253 bytes
     * @return the frame
     */
    public static byte[] encode(UnitId address, byte[] pdu) {
        return encode(address, pdu, '\n');
    }

    /**
     * Encodes a frame for a line that uses another end character than LF.
     *
     * @param address   0 to 247
     * @param pdu       1 to 253 bytes
     * @param delimiter the character that follows CR
     * @return the frame
     */
    public static byte[] encode(UnitId address, byte[] pdu, int delimiter) {
        SerialFrame.requireEncodable(address, pdu);
        byte[] binary = new byte[pdu.length + 2];
        binary[0] = (byte) address.value();
        System.arraycopy(pdu, 0, binary, 1, pdu.length);
        binary[pdu.length + 1] = (byte) Lrc.compute(binary, 0, pdu.length + 1);
        byte[] frame = new byte[2 * binary.length + 3];
        frame[0] = ':';
        for (int i = 0; i < binary.length; i++) {
            frame[1 + 2 * i] = (byte) HEX[(binary[i] & 0xF0) >>> 4];
            frame[2 + 2 * i] = (byte) HEX[binary[i] & 0x0F];
        }
        frame[frame.length - 2] = '\r';
        frame[frame.length - 1] = (byte) delimiter;
        return frame;
    }

    /**
     * Decodes one complete frame.
     *
     * @param frame the frame from {@code ':'} to LF, without other bytes
     * @return the content
     * @throws DecodeException if a delimiter, a character, the size or the LRC is wrong
     */
    public static SerialFrame decode(byte[] frame) {
        if (frame.length > Limits.ASCII_ADU_MAX) {
            throw DecodeException.of(Reason.TOO_LONG, "ASCII frame longer than 513 characters", frame);
        }
        // ':', address, function and LRC as two characters each, CR, LF
        if (frame.length < 9 || frame[0] != ':' || frame[frame.length - 2] != '\r') {
            throw DecodeException.of(Reason.TRUNCATED, "ASCII frame delimiters or length", frame);
        }
        return content(Arrays.copyOfRange(frame, 1, frame.length - 2), frame);
    }

    /** Decodes the characters between {@code ':'} and CR. */
    static SerialFrame content(byte[] characters, byte[] input) {
        if (characters.length < 6 || characters.length % 2 != 0) {
            throw DecodeException.of(Reason.LENGTH_MISMATCH, "odd or short character count", input);
        }
        byte[] binary = new byte[characters.length / 2];
        for (int i = 0; i < binary.length; i++) {
            binary[i] = (byte) (digit(characters[2 * i], input) << 4 | digit(characters[2 * i + 1], input));
        }
        if ((binary[binary.length - 1] & 0xFF) != Lrc.compute(binary, 0, binary.length - 1)) {
            throw DecodeException.of(Reason.BAD_CHECKSUM, "LRC", input);
        }
        return new SerialFrame(new UnitId(binary[0] & 0xFF), DataBytes.copyOfRange(binary, 1, binary.length - 1));
    }

    private static int digit(byte c, byte[] input) {
        if (c >= '0' && c <= '9') {
            return c - '0';
        }
        if (c >= 'A' && c <= 'F') {
            return c - 'A' + 10;
        }
        throw DecodeException.of(Reason.BAD_CHARACTER, "not a hexadecimal character", input);
    }
}
