package com.monindo.protocol.modbus.codec;

import static com.monindo.protocol.modbus.codec.Samples.hex;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.monindo.protocol.modbus.DataBytes;
import com.monindo.protocol.modbus.DecodeException;
import com.monindo.protocol.modbus.DecodeException.Reason;
import com.monindo.protocol.modbus.UnitId;
import com.monindo.protocol.modbus.kb.Requirement;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** MBAP, CRC, LRC and the frame decoders over scripted byte streams. */
class FramingTest {

    private static final UnitId SLAVE = new UnitId(1);
    private static final byte[] REQUEST_PDU = hex("03006b0003");

    private static byte[] join(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] part : parts) {
            out.writeBytes(part);
        }
        return out.toByteArray();
    }

    private static SerialFrame frame(byte[] pdu) {
        return new SerialFrame(SLAVE, DataBytes.of(pdu));
    }

    /** Feeds the decoder in pieces of the given size. */
    private static List<SerialFrame> feed(RtuDecoder decoder, byte[] stream, int piece) {
        List<SerialFrame> frames = new ArrayList<>();
        for (int at = 0; at < stream.length; at += piece) {
            frames.addAll(decoder.accept(stream, at, Math.min(piece, stream.length - at)));
        }
        return frames;
    }

    @Test
    @Requirement("REQ-RTU-005")
    void crcAndLrcOfKnownData() {
        byte[] data = hex("0103006b0003");
        assertThat(Crc16.compute(data, 0, data.length)).isEqualTo(0x1774);
        assertThat(Lrc.compute(data, 0, data.length)).isEqualTo(0x8E);
    }

    @Test
    @Tag("security")
    @Requirement({"REQ-MBAP-001", "REQ-MBAP-003", "SEC-DEC-002", "SEC-DEC-004"})
    void mbapLengthBounds() {
        assertThat(Mbap.decodeHeader(hex("00010000000201")).pduLength()).isEqualTo(1);
        assertThat(Mbap.decodeHeader(hex("0001000000fe01")).pduLength()).isEqualTo(253);
        assertThat(Mbap.decodeHeader(hex("00010007000201")).protocolId()).isEqualTo(7);
        for (String header : List.of("00010000000001", "00010000000101", "0001000000ff01", "00010000ffff01",
                "000100000002")) {
            assertThatExceptionOfType(DecodeException.class).as(header)
                    .isThrownBy(() -> Mbap.decodeHeader(hex(header)));
        }
        // The length field announces more bytes than the unit has.
        assertThatExceptionOfType(DecodeException.class).isThrownBy(() -> Mbap.decode(hex("0001000000030103")));
        assertThatExceptionOfType(DecodeException.class).isThrownBy(() -> Mbap.decode(new byte[261]))
                .matches(e -> e.reason() == Reason.TOO_LONG);
        byte[] largest = Mbap.encode(0xFFFF, SLAVE, new byte[253]);
        assertThat(largest).hasSize(Limits.TCP_ADU_MAX);
        assertThat(Mbap.decode(largest).header().transactionId()).isEqualTo(0xFFFF);
        assertThatIllegalArgumentException().isThrownBy(() -> Mbap.encode(0x10000, SLAVE, new byte[1]));
        assertThatIllegalArgumentException().isThrownBy(() -> Mbap.encode(0, SLAVE, new byte[0]));
        assertThatIllegalArgumentException().isThrownBy(() -> Mbap.encode(0, SLAVE, new byte[254]));
    }

    @Test
    @Tag("security")
    @Requirement({"REQ-RTU-001", "REQ-SER-003", "SEC-DEC-004", "SEC-VAL-001"})
    void rtuFrameBounds() {
        assertThat(RtuFramer.encode(SLAVE, new byte[253])).hasSize(Limits.RTU_ADU_MAX);
        assertThatIllegalArgumentException().isThrownBy(() -> RtuFramer.encode(SLAVE, new byte[254]));
        assertThatIllegalArgumentException().isThrownBy(() -> RtuFramer.encode(SLAVE, new byte[0]));
        assertThatIllegalArgumentException().isThrownBy(() -> RtuFramer.encode(new UnitId(248), REQUEST_PDU));
        assertThatExceptionOfType(DecodeException.class).isThrownBy(() -> RtuFramer.decode(new byte[3]));
        assertThatExceptionOfType(DecodeException.class).isThrownBy(() -> RtuFramer.decode(new byte[257]));
        assertThatExceptionOfType(DecodeException.class).isThrownBy(() -> RtuFramer.decode(new byte[8]))
                .matches(e -> e.reason() == Reason.BAD_CHECKSUM);
    }

    @Test
    @Tag("security")
    @Requirement({"REQ-RTU-001", "SEC-SER-001"})
    void rtuDecoderFindsEveryRequestAndResponseWhereverTheStreamSplits() {
        for (ModbusRequest request : Samples.requests()) {
            delimits(RtuDecoder.Direction.REQUEST, PduCodec.encode(request));
        }
        for (ModbusResponse response : Samples.responses()) {
            delimits(RtuDecoder.Direction.RESPONSE, PduCodec.encode(response));
        }
    }

    private static void delimits(RtuDecoder.Direction direction, byte[] pdu) {
        byte[] bytes = RtuFramer.encode(SLAVE, pdu);
        for (int piece : new int[] {1, 3, bytes.length}) {
            RtuDecoder decoder = new RtuDecoder(direction);
            List<SerialFrame> frames = feed(decoder, bytes, piece);
            if (frames.isEmpty()) {
                // The content does not give the length: the silence of the line ends the frame.
                frames = decoder.endOfFrame();
            }
            assertThat(frames).as(java.util.HexFormat.of().formatHex(pdu)).containsExactly(frame(pdu));
            assertThat(decoder.checksumErrors()).isZero();
            assertThat(decoder.discardedBytes()).isZero();
        }
    }

    @Test
    @Tag("security")
    @Requirement("SEC-SER-001")
    void rtuDecoderResynchronisesAfterNoiseAndBadChecksums() {
        byte[] good = RtuFramer.encode(SLAVE, REQUEST_PDU);
        byte[] bad = good.clone();
        bad[bad.length - 1] ^= 1;
        RtuDecoder decoder = new RtuDecoder(RtuDecoder.Direction.REQUEST);
        assertThat(feed(decoder, join(bad, good, good), 1)).containsExactly(frame(REQUEST_PDU), frame(REQUEST_PDU));
        assertThat(decoder.checksumErrors()).isEqualTo(1);
        assertThat(decoder.discardedBytes()).isEqualTo(bad.length);

        // A reserved address cannot start a frame.
        decoder = new RtuDecoder(RtuDecoder.Direction.REQUEST);
        assertThat(feed(decoder, join(hex("fffefd"), good), 2)).containsExactly(frame(REQUEST_PDU));
        assertThat(decoder.discardedBytes()).isEqualTo(3);

        // Noise that looks like the start of a long frame: the silence discards it, and the next frame is found.
        decoder = new RtuDecoder(RtuDecoder.Direction.RESPONSE);
        byte[] response = RtuFramer.encode(SLAVE, hex("0302000a"));
        assertThat(feed(decoder, join(hex("0103c8"), response), 4)).isEmpty();
        assertThat(decoder.endOfFrame()).isEmpty();
        assertThat(decoder.checksumErrors()).isEqualTo(1);
        assertThat(feed(decoder, response, 4)).containsExactly(frame(hex("0302000a")));
    }

    @Test
    @Tag("security")
    @Requirement({"SEC-SER-001", "SEC-DEC-004"})
    void rtuDecoderStaysBounded() {
        RtuDecoder decoder = new RtuDecoder(RtuDecoder.Direction.REQUEST);
        byte[] flood = new byte[10_000];
        java.util.Arrays.fill(flood, (byte) 0x41); // address 65, unknown function: no length
        assertThat(feed(decoder, flood, 999)).isEmpty();
        assertThat(decoder.discardedBytes()).isGreaterThanOrEqualTo(flood.length - Limits.RTU_ADU_MAX);
        assertThat(decoder.endOfFrame()).isEmpty();
        assertThat(decoder.discardedBytes()).isEqualTo(flood.length);
        assertThat(decoder.checksumErrors()).isEqualTo(1);

        decoder.accept(hex("0103"), 0, 2);
        decoder.reset();
        assertThat(decoder.discardedBytes()).isEqualTo(flood.length + 2);
        assertThat(decoder.endOfFrame()).isEmpty();
        assertThat(feed(decoder, RtuFramer.encode(SLAVE, REQUEST_PDU), 8)).containsExactly(frame(REQUEST_PDU));
    }

    @Test
    @Tag("security")
    @Requirement("SEC-SER-001")
    void aFrameInsideTheDataOfAnotherFrameIsNotExecuted() {
        byte[] hidden = RtuFramer.encode(SLAVE, hex("0600010003"));
        byte[] outer = RtuFramer.encode(SLAVE, PduCodec.encode(new ModbusRequest.WriteMultipleRegisters(0,
                com.monindo.protocol.modbus.RegisterValues.of(
                        (hidden[0] & 0xFF) << 8 | hidden[1] & 0xFF, (hidden[2] & 0xFF) << 8 | hidden[3] & 0xFF,
                        (hidden[4] & 0xFF) << 8 | hidden[5] & 0xFF, (hidden[6] & 0xFF) << 8 | hidden[7] & 0xFF))));
        RtuDecoder decoder = new RtuDecoder(RtuDecoder.Direction.REQUEST);
        List<SerialFrame> frames = feed(decoder, outer, 1);
        assertThat(frames).hasSize(1);
        assertThat(frames.get(0).pdu().get(0)).isEqualTo(16);

        // The same with a damaged CRC: the frame fails, and nothing inside it is taken.
        byte[] damaged = outer.clone();
        damaged[damaged.length - 1] ^= 1;
        for (int piece : new int[] {1, damaged.length}) {
            decoder = new RtuDecoder(RtuDecoder.Direction.REQUEST);
            assertThat(feed(decoder, damaged, piece)).isEmpty();
            assertThat(decoder.endOfFrame()).isEmpty();
        }

        // A frame that stops right after the hidden one: the silence does not take its end.
        decoder = new RtuDecoder(RtuDecoder.Direction.REQUEST);
        assertThat(feed(decoder, java.util.Arrays.copyOf(outer, 7 + hidden.length), 1)).isEmpty();
        assertThat(decoder.endOfFrame()).isEmpty();
    }

    @Test
    void rtuDecoderDropsImpossibleLengths() {
        RtuDecoder decoder = new RtuDecoder(RtuDecoder.Direction.RESPONSE);
        byte[] good = RtuFramer.encode(SLAVE, hex("0302000a"));
        assertThat(feed(decoder, join(hex("0118ffff"), good), 1)).containsExactly(frame(hex("0302000a")));
        decoder = new RtuDecoder(RtuDecoder.Direction.RESPONSE);
        assertThat(feed(decoder, join(hex("012b0e010100000300ff" + "00".repeat(260)), good), 1))
                .contains(frame(hex("0302000a")));
    }

    private static byte[] ascii(String text) {
        return text.getBytes(StandardCharsets.US_ASCII);
    }

    private static List<SerialFrame> feed(AsciiDecoder decoder, String stream) {
        byte[] bytes = ascii(stream);
        return decoder.accept(bytes, 0, bytes.length);
    }

    @Test
    @Tag("security")
    @Requirement({"REQ-ASC-002", "SEC-SER-001"})
    void asciiColonRestartsTheFrame() {
        AsciiDecoder decoder = new AsciiDecoder();
        assertThat(feed(decoder, "noise\r\n:01030:0103006B00038E\r\n")).containsExactly(frame(REQUEST_PDU));
        assertThat(decoder.errors()).isEqualTo(1);
    }

    @Test
    @Tag("security")
    @Requirement({"REQ-ASC-001", "REQ-ASC-004", "SEC-DEC-003", "SEC-SER-001"})
    void asciiRefusesDamagedFrames() {
        for (String damaged : List.of(":0103006B00038F\r\n", ":0103006B00038E\n", ":0103006b00038e\r\n",
                ":0103006B00038\r\n", ":01\r\n", ":\n", ":0103006B000 8E\r\n")) {
            AsciiDecoder decoder = new AsciiDecoder();
            assertThat(feed(decoder, damaged)).as(damaged).isEmpty();
            assertThat(decoder.errors()).as(damaged).isEqualTo(1);
            assertThatExceptionOfType(DecodeException.class).as(damaged)
                    .isThrownBy(() -> AsciiFramer.decode(ascii(damaged)));
        }
        assertThatExceptionOfType(DecodeException.class)
                .isThrownBy(() -> AsciiFramer.decode(ascii("x0103006B00038E\r\n")));
    }

    @Test
    @Tag("security")
    @Requirement({"REQ-ASC-001", "SEC-DEC-004", "SEC-SER-001"})
    void asciiDecoderStaysBounded() {
        byte[] largest = AsciiFramer.encode(SLAVE, new byte[253]);
        assertThat(largest).hasSize(Limits.ASCII_ADU_MAX);
        AsciiDecoder decoder = new AsciiDecoder();
        assertThat(decoder.accept(largest, 0, largest.length)).containsExactly(frame(new byte[253]));
        assertThat(feed(decoder, ":" + "0".repeat(10_000) + "\r\n")).isEmpty();
        assertThat(decoder.errors()).isEqualTo(1);
        assertThatExceptionOfType(DecodeException.class).isThrownBy(() -> AsciiFramer.decode(new byte[514]))
                .matches(e -> e.reason() == Reason.TOO_LONG);
        feed(decoder, ":01");
        decoder.reset();
        assertThat(decoder.errors()).isEqualTo(2);
    }
}
