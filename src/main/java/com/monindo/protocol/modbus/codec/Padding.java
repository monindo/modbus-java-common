package com.monindo.protocol.modbus.codec;

import java.util.Arrays;

/**
 * Finds bytes that a faulty peer adds after the end of a PDU. The end is what the function code and the length fields
 * declare. A PDU whose end is not known, or that is shorter than declared, stays as it is.
 */
public final class Padding {

    private Padding() {
    }

    /**
     * Cuts the bytes after the end of a request.
     *
     * @param pdu the request
     * @return the same array if nothing follows the end
     */
    public static byte[] trimRequest(byte[] pdu) {
        if (pdu.length == 0) {
            return pdu;
        }
        return cut(pdu, switch (pdu[0] & 0xFF) {
            case 1, 2, 3, 4, 5, 6 -> 5;
            case 7, 11, 12, 17 -> 1;
            case 15, 16 -> counted(pdu, 5);
            case 20, 21 -> counted(pdu, 1);
            case 22 -> 7;
            case 23 -> counted(pdu, 9);
            case 24 -> 3;
            default -> pdu.length;
        });
    }

    /**
     * Cuts the bytes after the end of a response.
     *
     * @param pdu the response
     * @return the same array if nothing follows the end
     */
    public static byte[] trimResponse(byte[] pdu) {
        if (pdu.length == 0) {
            return pdu;
        }
        if ((pdu[0] & 0x80) != 0) {
            return cut(pdu, 2);
        }
        return cut(pdu, switch (pdu[0] & 0xFF) {
            case 1, 2, 3, 4, 12, 17, 20, 21, 23 -> counted(pdu, 1);
            case 5, 6, 11, 15, 16 -> 5;
            case 7 -> 2;
            case 22 -> 7;
            case 24 -> pdu.length < 3 ? pdu.length : 3 + ((pdu[1] & 0xFF) << 8 | pdu[2] & 0xFF);
            default -> pdu.length;
        });
    }

    /** The end of a PDU whose byte count is at {@code at}. */
    private static int counted(byte[] pdu, int at) {
        return pdu.length <= at ? pdu.length : at + 1 + (pdu[at] & 0xFF);
    }

    private static byte[] cut(byte[] pdu, int end) {
        return end < pdu.length ? Arrays.copyOf(pdu, end) : pdu;
    }
}
