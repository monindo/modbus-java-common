package com.monindo.protocol.modbus.codec;

import static org.assertj.core.api.Assertions.assertThat;

import com.monindo.protocol.modbus.DataBytes;
import com.monindo.protocol.modbus.DecodeException;
import com.monindo.protocol.modbus.FunctionCode;
import com.monindo.protocol.modbus.RegisterValues;
import com.monindo.protocol.modbus.UnitId;
import com.monindo.protocol.modbus.kb.Requirement;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.Tag;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.Size;

/** Random and mutated input, with fixed seeds (internal/security/FUZZING_STRATEGY.md). */
@Tag("security")
class DecoderFuzzProperties {

    private static final String SEED = "20261213";

    @Provide
    Arbitrary<byte[]> noise() {
        return Arbitraries.bytes().array(byte[].class).ofMaxSize(600);
    }

    /** A valid PDU of any function with up to four bytes changed, removed or added. */
    @Provide
    Arbitrary<byte[]> mutated() {
        List<byte[]> pdus = new ArrayList<>();
        Samples.requests().forEach(r -> pdus.add(PduCodec.encode(r)));
        Samples.responses().forEach(r -> pdus.add(PduCodec.encode(r)));
        Arbitrary<int[]> edits = Combinators
                .combine(Arbitraries.integers().between(0, 2), Arbitraries.integers().between(0, 260),
                        Arbitraries.integers().between(0, 255))
                .as((kind, at, value) -> new int[] {kind, at, value});
        return Combinators.combine(Arbitraries.of(pdus), edits.list().ofMinSize(1).ofMaxSize(4))
                .as((pdu, list) -> {
                    List<Byte> bytes = new ArrayList<>();
                    for (byte b : pdu) {
                        bytes.add(b);
                    }
                    for (int[] e : list) {
                        int at = bytes.isEmpty() ? 0 : e[1] % bytes.size();
                        if (e[0] == 0 && !bytes.isEmpty()) {
                            bytes.set(at, (byte) e[2]);
                        } else if (e[0] == 1 && !bytes.isEmpty()) {
                            bytes.remove(at);
                        } else {
                            bytes.add(at, (byte) e[2]);
                        }
                    }
                    byte[] out = new byte[bytes.size()];
                    for (int i = 0; i < out.length; i++) {
                        out[i] = bytes.get(i);
                    }
                    return out;
                });
    }

    private static void allDecoders(byte[] input) {
        try {
            byte[] again = PduCodec.encode(PduCodec.decodeRequest(input));
            assertThat(again.length).isLessThanOrEqualTo(Limits.PDU_MAX);
        } catch (DecodeException refused) {
            assertThat(refused.getMessage().length()).isLessThan(200);
        }
        int function = input.length == 0 ? 1 : input[0] & 0x7F;
        if (function != 0) {
            try {
                byte[] again = PduCodec.encode(PduCodec.decodeResponse(input, new FunctionCode(function)));
                assertThat(again.length).isLessThanOrEqualTo(Limits.PDU_MAX);
            } catch (DecodeException refused) {
                assertThat(refused.getMessage().length()).isLessThan(200);
            }
        }
        RequestValidator.validate(input);
        refusedOrDecoded(() -> Mbap.decode(input));
        refusedOrDecoded(() -> Mbap.decodeHeader(input));
        refusedOrDecoded(() -> RtuFramer.decode(input));
        refusedOrDecoded(() -> AsciiFramer.decode(input));
    }

    private static void refusedOrDecoded(Runnable decode) {
        try {
            decode.run();
        } catch (DecodeException refused) {
            assertThat(refused.reason()).isNotNull();
        }
    }

    @Property(seed = SEED, tries = 5000)
    @Requirement({"SEC-DEC-001", "SEC-DEC-002", "SEC-DEC-003"})
    void randomBytes(@ForAll("noise") byte[] input) {
        allDecoders(input);
    }

    @Property(seed = SEED, tries = 5000)
    @Requirement({"SEC-DEC-001", "SEC-DEC-002", "SEC-DEC-003", "SEC-DEC-004"})
    void mutatedPdus(@ForAll("mutated") byte[] input) {
        allDecoders(input);
    }

    @Property(seed = SEED, tries = 1000)
    @Requirement("SEC-SER-001")
    void serialStreamsNeverFailAndKeepOnlyOneFrame(@ForAll("noise") byte[] before, @ForAll("noise") byte[] after,
            @ForAll @IntRange(min = 1, max = 64) int piece) {
        byte[] stream = new byte[before.length + after.length];
        System.arraycopy(before, 0, stream, 0, before.length);
        System.arraycopy(after, 0, stream, before.length, after.length);
        for (RtuDecoder rtu : List.of(new RtuDecoder(RtuDecoder.Direction.REQUEST),
                new RtuDecoder(RtuDecoder.Direction.RESPONSE), RtuDecoder.ofSlave(Set.of(new UnitId(1))))) {
            AsciiDecoder ascii = new AsciiDecoder();
            for (int at = 0; at < stream.length; at += piece) {
                int length = Math.min(piece, stream.length - at);
                rtu.accept(stream, at, length);
                ascii.accept(stream, at, length);
            }
            rtu.endOfFrame();
            assertThat(rtu.discardedBytes()).isBetween(0L, (long) stream.length);
        }
    }

    /** A frame that follows noise is found: the decoder does not stay out of step. */
    @Property(seed = SEED, tries = 1000)
    @Requirement("SEC-SER-001")
    void rtuRecoversAfterNoiseAndSilence(@ForAll("noise") byte[] noise) {
        byte[] frame = RtuFramer.encode(new UnitId(1), Samples.hex("03006b0003"));
        for (RtuDecoder decoder : List.of(new RtuDecoder(RtuDecoder.Direction.REQUEST),
                RtuDecoder.ofSlave(Set.of(new UnitId(1))), RtuDecoder.ofSlave(Set.of(new UnitId(9))))) {
            decoder.accept(noise, 0, noise.length);
            decoder.endOfFrame();
            assertThat(decoder.accept(frame, 0, frame.length)).hasSize(1);
        }
    }

    /**
     * A line with several slaves. The data of the other slaves holds writes to this slave, some slaves do not answer
     * and get their request again, and the stream splits anywhere. This slave gets only the requests that the master
     * sent to it, in their order, and all of them when a silence follows each frame.
     */
    @Property(seed = SEED, tries = 3000)
    @Requirement({"SEC-SER-001", "REQ-SER-005"})
    void aSlaveGetsOnlyTheRequestsOfTheMaster(@ForAll long seed) {
        Random random = new Random(seed);
        UnitId own = new UnitId(1);
        RtuDecoder decoder = RtuDecoder.ofSlave(Set.of(own));
        boolean silences = random.nextBoolean();
        List<byte[]> line = new ArrayList<>();
        List<SerialFrame> sent = new ArrayList<>();
        for (int exchange = 0; exchange < 12; exchange++) {
            if (random.nextInt(3) == 0) {
                byte[] pdu = {3, (byte) random.nextInt(256), (byte) random.nextInt(256), 0,
                    (byte) (1 + random.nextInt(9))};
                sent.add(new SerialFrame(own, DataBytes.of(pdu)));
                line.add(RtuFramer.encode(own, pdu));
                continue;
            }
            UnitId other = new UnitId(2 + random.nextInt(3));
            int quantity = 1 + random.nextInt(20);
            byte[] address = {(byte) random.nextInt(256), (byte) random.nextInt(256)};
            byte[] request;
            byte[] response;
            switch (random.nextInt(3)) {
                case 0 -> {
                    request = pdu(new byte[] {3}, address, new byte[] {0, (byte) quantity});
                    response = pdu(new byte[] {3, (byte) (2 * quantity)}, data(random, own, 2 * quantity));
                }
                case 1 -> {
                    request = pdu(new byte[] {16}, address, new byte[] {0, (byte) quantity, (byte) (2 * quantity)},
                            data(random, own, 2 * quantity));
                    response = pdu(new byte[] {16}, address, new byte[] {0, (byte) quantity});
                }
                default -> {
                    int written = 1 + random.nextInt(20);
                    request = pdu(new byte[] {23}, address, new byte[] {0, (byte) quantity, 0, 16, 0, (byte) written,
                        (byte) (2 * written)}, data(random, own, 2 * written));
                    response = pdu(new byte[] {23, (byte) (2 * quantity)}, data(random, own, 2 * quantity));
                }
            }
            for (int again = random.nextInt(4) == 0 ? 2 : 1; again > 0; again--) {
                line.add(RtuFramer.encode(other, request));
            }
            switch (random.nextInt(6)) {
                case 0 -> { }
                case 1 -> line.add(RtuFramer.encode(other, new byte[] {(byte) (request[0] | 0x80), 2}));
                default -> line.add(RtuFramer.encode(other, response));
            }
        }

        List<SerialFrame> given = new ArrayList<>();
        for (byte[] frame : line) {
            for (int at = 0; at < frame.length;) {
                int piece = Math.min(frame.length - at, 1 + random.nextInt(20));
                given.addAll(decoder.accept(frame, at, piece));
                at += piece;
            }
            if (silences) {
                given.addAll(decoder.endOfFrame());
            }
        }
        given.addAll(decoder.endOfFrame());
        List<SerialFrame> mine = given.stream().filter(frame -> frame.address().equals(own)).toList();
        if (silences) {
            assertThat(mine).isEqualTo(sent);
            assertThat(decoder.checksumErrors()).isZero();
        } else {
            int next = 0;
            for (SerialFrame frame : mine) {
                while (next < sent.size() && !sent.get(next).equals(frame)) {
                    next++;
                }
                assertThat(next).as("%s is not a request of the master", frame).isLessThan(sent.size());
                next++;
            }
        }
    }

    private static byte[] pdu(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] part : parts) {
            out.writeBytes(part);
        }
        return out.toByteArray();
    }

    /** Random data that can hold a write to a slave, as a frame with a good CRC. */
    private static byte[] data(Random random, UnitId target, int length) {
        byte[] data = new byte[length];
        random.nextBytes(data);
        byte[] hidden = RtuFramer.encode(target, Samples.hex("0600010003"));
        if (length >= hidden.length && random.nextBoolean()) {
            System.arraycopy(hidden, 0, data, random.nextInt(length - hidden.length + 1), hidden.length);
        }
        return data;
    }

    @Property(seed = SEED, tries = 2000)
    void registerWritesSurviveTheRoundTrip(@ForAll @IntRange(min = 0, max = 0xFF00) int address,
            @ForAll @Size(min = 1, max = 123) List<@IntRange(min = 0, max = 0xFFFF) Integer> values) {
        var request = new ModbusRequest.WriteMultipleRegisters(address,
                RegisterValues.of(values.stream().mapToInt(Integer::intValue).toArray()));
        assertThat(PduCodec.decodeRequest(PduCodec.encode(request))).isEqualTo(request);
    }

    @Property(seed = SEED, tries = 2000)
    void framesSurviveTheRoundTrip(@ForAll @IntRange(min = 0, max = 247) int address,
            @ForAll @Size(min = 1, max = 253) byte[] pdu) {
        SerialFrame frame = new SerialFrame(new UnitId(address), DataBytes.of(pdu));
        assertThat(RtuFramer.decode(RtuFramer.encode(frame.address(), pdu))).isEqualTo(frame);
        assertThat(AsciiFramer.decode(AsciiFramer.encode(frame.address(), pdu))).isEqualTo(frame);
        assertThat(Mbap.decode(Mbap.encode(address, frame.address(), pdu)).pdu()).isEqualTo(frame.pdu());
    }
}
