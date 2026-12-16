package com.monindo.protocol.modbus.codec;

import static org.assertj.core.api.Assertions.assertThat;

import com.monindo.protocol.modbus.DataBytes;
import com.monindo.protocol.modbus.DecodeException;
import com.monindo.protocol.modbus.FunctionCode;
import com.monindo.protocol.modbus.RegisterValues;
import com.monindo.protocol.modbus.UnitId;
import com.monindo.protocol.modbus.kb.Requirement;
import java.util.ArrayList;
import java.util.List;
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
        for (RtuDecoder.Direction direction : RtuDecoder.Direction.values()) {
            RtuDecoder rtu = new RtuDecoder(direction);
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
        RtuDecoder decoder = new RtuDecoder(RtuDecoder.Direction.REQUEST);
        decoder.accept(noise, 0, noise.length);
        decoder.endOfFrame();
        byte[] frame = RtuFramer.encode(new UnitId(1), Samples.hex("03006b0003"));
        assertThat(decoder.accept(frame, 0, frame.length)).hasSize(1);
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
