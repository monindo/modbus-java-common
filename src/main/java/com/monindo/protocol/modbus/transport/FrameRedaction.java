package com.monindo.protocol.modbus.transport;

import com.monindo.protocol.modbus.codec.Limits;
import com.monindo.protocol.modbus.codec.PduCodec;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Copies a frame for an anomaly report and removes the data that can belong to the site and is not a plain number:
 * the texts of the device identification, the contents of file records, and the data of device-specific functions.
 * Numbers stay: addresses, quantities, register and coil values, diagnostics data. The walk follows the declared
 * lengths and never reads past the frame, so it accepts any input; where a length runs past the end, the rest of the
 * frame is removed.
 */
final class FrameRedaction {

    /** Device identification texts. */
    static final String TEXT = "text";
    /** File record contents. */
    static final String FILE_DATA = "file-data";
    /** Data of a function that the library does not read: proprietary, user-defined or encapsulated. */
    static final String DEVICE_DATA = "device-data";

    private static final int REPORT_SERVER_ID = 17;
    private static final int READ_FILE_RECORD = 20;
    private static final int WRITE_FILE_RECORD = 21;
    private static final int ENCAPSULATED = 43;
    /** Function codes whose data are numbers only. */
    private static final boolean[] NUMBERS = new boolean[128];

    static {
        for (int f : new int[] {1, 2, 3, 4, 5, 6, 7, 8, 11, 12, 15, 16, 22, 23, 24}) {
            NUMBERS[f] = true;
        }
    }

    /** Where the octets of a frame start. */
    enum Layer {
        /** The MBAP header, then the PDU. */
        MBAP("mbap", Limits.MBAP_HEADER),
        /** The PDU: function code and data. */
        PDU("pdu", 0);

        private final String label;
        private final int pduOffset;

        Layer(String label, int pduOffset) {
            this.label = label;
            this.pduOffset = pduOffset;
        }

        String label() {
            return label;
        }

        int pduOffset() {
            return pduOffset;
        }
    }

    /** Octets that the redaction changed, and why. */
    record Redaction(int offset, int length, String why) {
    }

    /** The redacted copy and what changed in it. */
    record Redacted(byte[] octets, List<Redaction> redactions) {

        Redacted {
            octets = octets.clone();
        }

        @Override
        public byte[] octets() {
            return octets.clone();
        }
    }

    private FrameRedaction() {
    }

    /**
     * Copies and redacts a frame.
     *
     * @param frame   the octets; never changed
     * @param layer   where they start
     * @param request whether the PDU is a request; a response otherwise
     */
    static Redacted redact(byte[] frame, Layer layer, boolean request) {
        byte[] copy = frame.clone();
        List<Redaction> out = new ArrayList<>();
        int start = layer.pduOffset();
        if (copy.length > start) {
            pdu(copy, start, request, out);
        }
        return new Redacted(copy, List.copyOf(out));
    }

    private static void pdu(byte[] b, int start, boolean request, List<Redaction> out) {
        int function = b[start] & 0xFF;
        int data = start + 1;
        if (function >= 0x80 || NUMBERS[function]) {
            return; // an exception response holds a function and an exception code only
        }
        switch (function) {
            case REPORT_SERVER_ID -> {
                if (!request) {
                    blank(b, data + 1, b.length, DEVICE_DATA, out); // the byte count stays
                }
            }
            case READ_FILE_RECORD -> {
                if (!request) {
                    readFileGroups(b, data + 1, out);
                }
            }
            case WRITE_FILE_RECORD -> writeFileGroups(b, data + 1, out);
            case ENCAPSULATED -> encapsulated(b, data, request, out);
            default -> blank(b, data, b.length, DEVICE_DATA, out);
        }
    }

    /** Groups of a Read File Record response: length, reference type, then the record data. */
    private static void readFileGroups(byte[] b, int at, List<Redaction> out) {
        int i = at;
        while (i < b.length) {
            int length = b[i] & 0xFF;
            blank(b, i + 2, Math.min(b.length, i + 1 + length), FILE_DATA, out);
            i += 1 + length;
        }
    }

    /** Groups of a Write File Record request or response: 7 header octets, then the record data. */
    private static void writeFileGroups(byte[] b, int at, List<Redaction> out) {
        int i = at;
        while (i + 7 <= b.length) {
            int registers = (b[i + 5] & 0xFF) << 8 | b[i + 6] & 0xFF;
            int end = Math.min(b.length, i + 7 + 2 * registers);
            blank(b, i + 7, end, FILE_DATA, out);
            i = end;
        }
    }

    private static void encapsulated(byte[] b, int at, boolean request, List<Redaction> out) {
        if (at >= b.length) {
            return;
        }
        if ((b[at] & 0xFF) != PduCodec.MEI_DEVICE_IDENTIFICATION) {
            blank(b, at + 1, b.length, DEVICE_DATA, out);
            return;
        }
        if (request) {
            return; // read code and object id
        }
        // MEI type, read code, conformity level, more follows, next object id, number of objects; then the objects.
        int i = at + 6;
        while (i + 2 <= b.length) {
            int length = b[i + 1] & 0xFF;
            int end = Math.min(b.length, i + 2 + length);
            blank(b, i + 2, end, TEXT, out);
            i = end;
        }
    }

    /** Replaces {@code [from, to)}: a text with 'x', anything else with zeros. Nothing if the range is empty. */
    private static void blank(byte[] b, int from, int to, String why, List<Redaction> out) {
        if (from >= to) {
            return;
        }
        Arrays.fill(b, from, to, why.equals(TEXT) ? (byte) 'x' : 0);
        out.add(new Redaction(from, to - from, why));
    }
}
