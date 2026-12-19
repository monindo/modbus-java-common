package com.monindo.protocol.modbus.transport;

import static org.assertj.core.api.Assertions.assertThat;

import com.monindo.protocol.modbus.kb.Requirement;
import com.monindo.protocol.modbus.transport.FrameRedaction.Layer;
import com.monindo.protocol.modbus.transport.FrameRedaction.Redacted;
import com.monindo.protocol.modbus.transport.FrameRedaction.Redaction;
import java.util.HexFormat;
import java.util.Random;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("security")
@Requirement("SEC-LOG-002")
class FrameRedactionTest {

    private static byte[] hex(String text) {
        return HexFormat.of().parseHex(text.replace(" ", ""));
    }

    private static String hex(byte[] octets) {
        return HexFormat.of().formatHex(octets);
    }

    @Test
    void numbersStay() {
        byte[] readResponse = hex("03 04 0102 0304");
        byte[] writeRequest = hex("10 0000 0002 04 0a0b 0c0d");
        byte[] exception = hex("83 02");
        for (byte[] frame : new byte[][] {readResponse, writeRequest, exception}) {
            Redacted r = FrameRedaction.redact(frame, Layer.PDU, false);
            assertThat(r.octets()).isEqualTo(frame);
            assertThat(r.redactions()).isEmpty();
        }
        assertThat(FrameRedaction.redact(new byte[0], Layer.PDU, true).octets()).isEmpty();
        assertThat(FrameRedaction.redact(hex("0001 0000 0006 01"), Layer.MBAP, false).redactions()).isEmpty();
    }

    @Test
    void theTextsOfTheDeviceIdentificationGoAndTheirLengthsStay() {
        // MEI 14, read code 1, conformity 0x81, no more, next 0, two objects: "ACME" and "X1", then a cut object.
        byte[] response = hex("2b 0e 01 81 00 00 02 00 04 41434d45 01 02 5831 02 09 41");
        Redacted r = FrameRedaction.redact(response, Layer.PDU, false);
        assertThat(hex(r.octets())).isEqualTo("2b0e01810000020004" + "78787878" + "01027878" + "020978");
        assertThat(r.redactions()).containsExactly(new Redaction(9, 4, "text"), new Redaction(15, 2, "text"),
                new Redaction(19, 1, "text"));
        assertThat(response[9]).isEqualTo((byte) 'A'); // the received frame is never changed
        byte[] request = hex("2b 0e 01 00");
        assertThat(FrameRedaction.redact(request, Layer.PDU, true).octets()).isEqualTo(request);
    }

    @Test
    void anotherEncapsulatedInterfaceKeepsOnlyItsType() {
        Redacted r = FrameRedaction.redact(hex("2b 0d 01 02 03"), Layer.PDU, true);
        assertThat(hex(r.octets())).isEqualTo("2b0d000000");
        assertThat(r.redactions()).containsExactly(new Redaction(2, 3, "device-data"));
        assertThat(FrameRedaction.redact(hex("2b"), Layer.PDU, false).redactions()).isEmpty();
    }

    @Test
    void fileRecordsLoseTheirContents() {
        // Read File Record response: two groups of one register.
        Redacted read = FrameRedaction.redact(hex("14 08 03 06 1234 03 06 5678"), Layer.PDU, false);
        assertThat(hex(read.octets())).isEqualTo("1408030600000306" + "0000");
        assertThat(read.redactions()).containsExactly(new Redaction(4, 2, "file-data"),
                new Redaction(8, 2, "file-data"));
        assertThat(FrameRedaction.redact(hex("14 07 06 0001 0002 0001"), Layer.PDU, true).redactions()).isEmpty();
        // A group of length 0, then a group that runs past the end.
        Redacted odd = FrameRedaction.redact(hex("14 05 00 09 06 1234"), Layer.PDU, false);
        assertThat(hex(odd.octets())).isEqualTo("14050009060000");
        // Write File Record request: one group of two registers, then a header cut short.
        byte[] write = hex("15 0d 06 0004 0001 0002 aaaa bbbb 06 00");
        Redacted w = FrameRedaction.redact(write, Layer.PDU, true);
        assertThat(hex(w.octets())).isEqualTo("150d0600040001000200000000" + "0600");
        assertThat(w.redactions()).containsExactly(new Redaction(9, 4, "file-data"));
    }

    @Test
    void deviceSpecificDataGo() {
        Redacted serverId = FrameRedaction.redact(hex("11 03 2a ff 41"), Layer.PDU, false);
        assertThat(hex(serverId.octets())).isEqualTo("1103000000");
        assertThat(serverId.redactions()).containsExactly(new Redaction(2, 3, "device-data"));
        assertThat(FrameRedaction.redact(hex("11"), Layer.PDU, true).redactions()).isEmpty();
        Redacted proprietary = FrameRedaction.redact(hex("41 01 02"), Layer.PDU, true);
        assertThat(hex(proprietary.octets())).isEqualTo("410000");
        Redacted zero = FrameRedaction.redact(hex("00 05"), Layer.PDU, true);
        assertThat(zero.redactions()).containsExactly(new Redaction(1, 1, "device-data"));
    }

    @Test
    void anMbapFrameKeepsItsHeader() {
        byte[] adu = hex("0001 0000 0005 07 11 02 2a ff");
        Redacted r = FrameRedaction.redact(adu, Layer.MBAP, false);
        assertThat(hex(r.octets())).isEqualTo("00010000000507" + "11020000");
        assertThat(r.redactions()).containsExactly(new Redaction(9, 2, "device-data"));
    }

    @Test
    void anyInputIsWalkedWithinTheFrame() {
        Random random = new Random(42);
        for (int i = 0; i < 20_000; i++) {
            byte[] frame = new byte[random.nextInt(261)];
            random.nextBytes(frame);
            if (frame.length > 0 && random.nextBoolean()) {
                frame[0] = (byte) new int[] {17, 20, 21, 43, 65}[random.nextInt(5)];
            }
            Redacted r = FrameRedaction.redact(frame, random.nextBoolean() ? Layer.PDU : Layer.MBAP,
                    random.nextBoolean());
            assertThat(r.octets()).hasSameSizeAs(frame);
            assertThat(r.redactions()).hasSizeLessThanOrEqualTo(128)
                    .allMatch(x -> x.offset() >= 0 && x.length() > 0 && x.offset() + x.length() <= frame.length);
        }
    }
}
