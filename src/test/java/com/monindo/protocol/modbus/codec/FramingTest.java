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
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** MBAP, CRC, LRC and the frame decoders over scripted byte streams. */
class FramingTest {

    private static final UnitId SLAVE = new UnitId(1);
    private static final UnitId OTHER = new UnitId(2);
    private static final byte[] REQUEST_PDU = hex("03006b0003");
    /** A write to {@link #SLAVE}, which must never come out of the data of another frame. */
    private static final byte[] HIDDEN_PDU = hex("0600010003");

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

    private static RtuDecoder slave() {
        return RtuDecoder.ofSlave(Set.of(SLAVE));
    }

    private static SerialFrame toOther(String pdu) {
        return new SerialFrame(OTHER, DataBytes.of(hex(pdu)));
    }

    @Test
    @Tag("security")
    @Requirement({"SEC-SER-001", "REQ-SER-005"})
    void theResponseOfAnotherSlaveIsOneFrameAndNotARequest() {
        byte[] hidden = RtuFramer.encode(SLAVE, HIDDEN_PDU);
        byte[] request = RtuFramer.encode(OTHER, hex("0300000004"));
        byte[] response = RtuFramer.encode(OTHER, join(hex("0308"), hidden));
        for (int piece : new int[] {1, 5, 64}) {
            RtuDecoder decoder = slave();
            assertThat(feed(decoder, join(request, response), piece)).containsExactly(toOther("0300000004"));
            assertThat(decoder.passedResponses()).isEqualTo(1);
            assertThat(decoder.checksumErrors()).isZero();
            assertThat(decoder.discardedBytes()).isZero();
            assertThat(feed(decoder, RtuFramer.encode(SLAVE, REQUEST_PDU), piece)).containsExactly(frame(REQUEST_PDU));
        }

        // The request was lost: the frame is not a valid request, and it is a valid response.
        RtuDecoder decoder = slave();
        assertThat(feed(decoder, join(response, RtuFramer.encode(SLAVE, REQUEST_PDU)), 1))
                .containsExactly(frame(REQUEST_PDU));
        assertThat(decoder.passedResponses()).isEqualTo(1);
        assertThat(decoder.checksumErrors()).isZero();

        // A response with a wrong CRC: nothing inside it is taken.
        byte[] damaged = response.clone();
        damaged[damaged.length - 1] ^= 1;
        for (int piece : new int[] {1, damaged.length}) {
            decoder = slave();
            assertThat(feed(decoder, join(request, damaged), piece)).containsExactly(toOther("0300000004"));
            assertThat(decoder.endOfFrame()).isEmpty();
            assertThat(decoder.checksumErrors()).isEqualTo(1);
            assertThat(decoder.passedResponses()).isZero();
        }
    }

    @Test
    @Tag("security")
    @Requirement("SEC-SER-001")
    void aResponseThatStartsLikeARequestIsStillOneFrame() {
        // The data of the response makes its first 8 bytes a request with a good CRC. A write to this slave follows.
        byte[] start = hex("02030e000000");
        int crc = Crc16.compute(start, 0, start.length);
        byte[] data = join(hex("000000"), new byte[] {(byte) crc, (byte) (crc >>> 8)},
                RtuFramer.encode(SLAVE, HIDDEN_PDU), hex("00"));
        byte[] request = RtuFramer.encode(OTHER, hex("0300000007"));
        byte[] response = RtuFramer.encode(OTHER, join(hex("030e"), data));
        assertThat(RtuFramer.crcMatches(response, 0, 8)).isTrue();

        for (int piece : new int[] {1, 7, 64}) {
            RtuDecoder decoder = slave();
            assertThat(feed(decoder, join(request, response), piece)).containsExactly(toOther("0300000007"));
            assertThat(decoder.passedResponses()).isEqualTo(1);
            assertThat(decoder.checksumErrors()).isZero();
        }

        // With a wrong CRC, the frame fails as a response, and its start is not taken as a request.
        byte[] damaged = response.clone();
        damaged[damaged.length - 1] ^= 1;
        RtuDecoder decoder = slave();
        assertThat(feed(decoder, join(request, damaged), 1)).containsExactly(toOther("0300000007"));
        assertThat(decoder.endOfFrame()).isEmpty();
    }

    @Test
    @Requirement({"REQ-SER-005", "SEC-SER-001"})
    void aSlaveFollowsTheDialogueOfTheOtherSlaves() {
        byte[] request = RtuFramer.encode(OTHER, hex("0300000004"));
        byte[] own = RtuFramer.encode(SLAVE, REQUEST_PDU);

        // An exception response, then a request to this slave without a silence between them.
        RtuDecoder decoder = slave();
        assertThat(feed(decoder, join(request, RtuFramer.encode(OTHER, hex("8302")), own), 1))
                .containsExactly(toOther("0300000004"), frame(REQUEST_PDU));
        assertThat(decoder.checksumErrors()).isZero();
        decoder = slave();
        assertThat(feed(decoder, join(RtuFramer.encode(OTHER, hex("8302")), own), 1))
                .containsExactly(frame(REQUEST_PDU));
        assertThat(decoder.checksumErrors()).isZero();

        // The other slave does not answer, and the master sends the request again.
        decoder = slave();
        byte[] response = RtuFramer.encode(OTHER, hex("03080001000200030004"));
        assertThat(feed(decoder, join(request, request, response, own), 3))
                .containsExactly(toOther("0300000004"), toOther("0300000004"), frame(REQUEST_PDU));
        assertThat(decoder.passedResponses()).isEqualTo(1);
        assertThat(decoder.checksumErrors()).isZero();

        // The same with an address that looks like a long response: its byte count is not the one of the response.
        byte[] high = RtuFramer.encode(OTHER, hex("0364000004"));
        decoder = slave();
        assertThat(feed(decoder, join(high, high, response, own), 1))
                .containsExactly(toOther("0364000004"), toOther("0364000004"), frame(REQUEST_PDU));
        assertThat(decoder.checksumErrors()).isZero();

        // The address starts with the byte count of the response: the silence of the line ends the request.
        byte[] alike = RtuFramer.encode(OTHER, hex("0308000004"));
        decoder = slave();
        assertThat(feed(decoder, join(alike, alike), 1)).containsExactly(toOther("0308000004"));
        assertThat(decoder.endOfFrame()).containsExactly(toOther("0308000004"));
        assertThat(decoder.checksumErrors()).isZero();
        // Without a silence, this request is lost. The decoder then finds the response and the next request.
        decoder = slave();
        assertThat(feed(decoder, join(alike, alike, response, own, alike, response, own), 1)).containsExactly(
                toOther("0308000004"), frame(REQUEST_PDU), toOther("0308000004"), frame(REQUEST_PDU));
        assertThat(decoder.checksumErrors()).isEqualTo(1);
        assertThat(decoder.passedResponses()).isEqualTo(2);

        // A silence comes first: the bytes are lost, and the decoder expects no response.
        decoder = slave();
        assertThat(feed(decoder, join(alike, alike, Arrays.copyOf(response, 3)), 1))
                .containsExactly(toOther("0308000004"));
        assertThat(decoder.endOfFrame()).isEmpty();
        assertThat(decoder.checksumErrors()).isEqualTo(1);
        assertThat(feed(decoder, join(alike, response, own), 1))
                .containsExactly(toOther("0308000004"), frame(REQUEST_PDU));
        assertThat(decoder.passedResponses()).isEqualTo(1);

        // Function 23: the response is shorter than the request. The second read address starts with the byte count
        // of the response.
        for (String pdu : List.of("170000000200100001021234", "170400000200100001021234")) {
            byte[] readWrite = RtuFramer.encode(OTHER, hex(pdu));
            byte[] readWritten = RtuFramer.encode(OTHER, hex("170400010002"));
            decoder = slave();
            assertThat(feed(decoder, join(readWrite, readWrite, readWritten, own, readWrite, readWritten), 1))
                    .as(pdu).containsExactly(toOther(pdu), toOther(pdu), frame(REQUEST_PDU), toOther(pdu));
            assertThat(decoder.endOfFrame()).isEmpty();
            assertThat(decoder.passedResponses()).isEqualTo(2);
            assertThat(decoder.checksumErrors()).isZero();
        }

        // The confirmation of a write is equal to its request: the second frame is the response.
        byte[] write = RtuFramer.encode(OTHER, HIDDEN_PDU);
        decoder = slave();
        assertThat(feed(decoder, join(write, write, write), 1))
                .containsExactly(toOther("0600010003"), toOther("0600010003"));
        assertThat(decoder.passedResponses()).isEqualTo(1);

        // Nobody answers a broadcast.
        byte[] broadcast = RtuFramer.encode(UnitId.BROADCAST, HIDDEN_PDU);
        decoder = slave();
        assertThat(feed(decoder, join(broadcast, broadcast), 1)).hasSize(2);
        assertThat(decoder.passedResponses()).isZero();
    }

    @Test
    @Requirement({"REQ-SER-005", "SEC-SER-001"})
    void theDialogueOfEachFunctionWithAnotherSlavePasses() {
        byte[] own = RtuFramer.encode(SLAVE, REQUEST_PDU);
        // Each request and its response.
        List<String[]> dialogues = List.of(
                new String[] {"0100000009", "01028001"},
                new String[] {"0200000008", "020155"},
                new String[] {"0400000001", "04021234"},
                new String[] {"050001ff00", "050001ff00"},
                new String[] {"07", "0755"},
                new String[] {"08000b0000", "08000b0005"},
                new String[] {"0b", "0b00000005"},
                new String[] {"0c", "0c080000000500032000"},
                new String[] {"0f0000000a02ff03", "0f0000000a"},
                new String[] {"100001000204000a000b", "1000010002"},
                new String[] {"11", "110201ff"},
                new String[] {"1407060004000100" + "02", "14060506000a000b"},
                new String[] {"150906000400010001000a", "150906000400010001000a"},
                new String[] {"16000100ff0000", "16000100ff0000"},
                new String[] {"170000000200100001021234", "170400010002"},
                new String[] {"180001", "1800060002000a000b"},
                new String[] {"2b0e0100", "2b0e01010000010003414243"});
        for (String[] dialogue : dialogues) {
            byte[] request = RtuFramer.encode(OTHER, hex(dialogue[0]));
            byte[] response = RtuFramer.encode(OTHER, hex(dialogue[1]));
            for (int piece : new int[] {1, 6, 64}) {
                RtuDecoder decoder = slave();
                assertThat(feed(decoder, join(request, response, own), piece)).as(dialogue[0])
                        .containsExactly(toOther(dialogue[0]), frame(REQUEST_PDU));
                assertThat(decoder.passedResponses()).as(dialogue[0]).isEqualTo(1);
                assertThat(decoder.checksumErrors()).as(dialogue[0]).isZero();
                assertThat(decoder.discardedBytes()).as(dialogue[0]).isZero();
            }
            // The other slave does not answer the first time. This slave gets no frame but its request. When the
            // content does not tell the second request from a response, the request can be lost until the silence.
            RtuDecoder decoder = slave();
            assertThat(feed(decoder, join(request, request, response, own), 1)).as(dialogue[0])
                    .filteredOn(frame -> frame.address().equals(SLAVE)).isSubsetOf(frame(REQUEST_PDU));
            assertThat(decoder.endOfFrame()).as(dialogue[0]).isEmpty();
            assertThat(feed(decoder, own, 1)).as(dialogue[0]).containsExactly(frame(REQUEST_PDU));
        }
        // The same request again is a request, for the functions whose content tells it.
        for (int i : new int[] {0, 1, 2, 8, 9, 14}) {
            byte[] request = RtuFramer.encode(OTHER, hex(dialogues.get(i)[0]));
            byte[] response = RtuFramer.encode(OTHER, hex(dialogues.get(i)[1]));
            RtuDecoder decoder = slave();
            assertThat(feed(decoder, join(request, request, response, own), 1)).as(dialogues.get(i)[0])
                    .containsExactly(toOther(dialogues.get(i)[0]), toOther(dialogues.get(i)[0]), frame(REQUEST_PDU));
            assertThat(decoder.passedResponses()).isEqualTo(1);
            assertThat(decoder.checksumErrors()).isZero();
        }
    }

    @Test
    @Tag("security")
    @Requirement("SEC-SER-001")
    void aWriteThatComesAgainIsOneFrameAndNotAResponse() {
        // A write of 5 registers to another slave. Its first 8 bytes are a confirmation with a good CRC, and its data
        // holds a write to this slave.
        byte[] start = null;
        for (int address = 0; start == null; address++) {
            byte[] candidate = {2, 16, (byte) (address >>> 8), (byte) address, 0, 5};
            if ((Crc16.compute(candidate, 0, candidate.length) & 0xFF) == 10) {
                start = candidate;
            }
        }
        int crc = Crc16.compute(start, 0, start.length);
        byte[] pdu = join(Arrays.copyOfRange(start, 1, start.length), new byte[] {10, (byte) (crc >>> 8)},
                RtuFramer.encode(SLAVE, HIDDEN_PDU), hex("00"));
        byte[] request = RtuFramer.encode(OTHER, pdu);
        assertThat(RtuFramer.crcMatches(request, 0, 8)).isTrue();
        SerialFrame write = new SerialFrame(OTHER, DataBytes.of(pdu));
        byte[] own = RtuFramer.encode(SLAVE, REQUEST_PDU);

        // The other slave does not answer, and the master sends the write again.
        for (int piece : new int[] {1, 7, 64}) {
            RtuDecoder decoder = slave();
            assertThat(feed(decoder, join(request, request, own), piece))
                    .containsExactly(write, write, frame(REQUEST_PDU));
            assertThat(decoder.passedResponses()).isZero();
            assertThat(decoder.checksumErrors()).isZero();
        }

        // The second write is damaged: nothing inside it is taken.
        byte[] damaged = request.clone();
        damaged[damaged.length - 1] ^= 1;
        RtuDecoder decoder = slave();
        assertThat(feed(decoder, join(request, damaged), 1)).containsExactly(write);
        assertThat(decoder.endOfFrame()).isEmpty();
        assertThat(decoder.passedResponses()).isZero();

        // The confirmation of this write is equal to the start of the write: the silence of the line ends it.
        decoder = slave();
        assertThat(feed(decoder, join(request, Arrays.copyOf(request, 8)), 1)).containsExactly(write);
        assertThat(decoder.endOfFrame()).isEmpty();
        assertThat(decoder.passedResponses()).isEqualTo(1);
        assertThat(decoder.checksumErrors()).isZero();
        assertThat(feed(decoder, own, 1)).containsExactly(frame(REQUEST_PDU));

        // The confirmation of a usual write is one frame at once.
        byte[] usual = RtuFramer.encode(OTHER, hex("100001000204000a000b"));
        decoder = slave();
        assertThat(feed(decoder, join(usual, RtuFramer.encode(OTHER, hex("1000010002")), own), 1))
                .containsExactly(toOther("100001000204000a000b"), frame(REQUEST_PDU));
        assertThat(decoder.passedResponses()).isEqualTo(1);
        assertThat(decoder.checksumErrors()).isZero();
    }

    @Test
    @Requirement("REQ-SER-002")
    void aFrameForAnOwnAddressIsAlwaysARequest() {
        // Requests that have the layout of their response too. This side sends the responses of its addresses.
        for (String pdu : List.of("0600010003", "0303e80001", "0800040000", "0800010000", "16000100ff0000")) {
            byte[] request = RtuFramer.encode(SLAVE, hex(pdu));
            RtuDecoder decoder = slave();
            assertThat(feed(decoder, join(request, request), 1)).as(pdu)
                    .containsExactly(frame(hex(pdu)), frame(hex(pdu)));
            assertThat(decoder.passedResponses()).isZero();
            assertThat(decoder.checksumErrors()).isZero();
        }
        assertThatIllegalArgumentException().isThrownBy(() -> RtuDecoder.ofSlave(Set.of(UnitId.BROADCAST)));
        assertThatIllegalArgumentException().isThrownBy(() -> RtuDecoder.ofSlave(Set.of(new UnitId(248))));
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
