package com.monindo.protocol.modbus.anomaly;

import com.monindo.protocol.modbus.DecodeException;
import com.monindo.protocol.modbus.UnitId;
import com.monindo.protocol.modbus.codec.Mbap;
import com.monindo.protocol.modbus.codec.ModbusRequest;
import com.monindo.protocol.modbus.codec.ModbusResponse;
import com.monindo.protocol.modbus.codec.Padding;
import com.monindo.protocol.modbus.codec.PduCodec;
import java.util.Optional;
import java.util.Set;

/**
 * Replays the frame at fault of an {@link AnomalyReport} through the library's decoders, in the order of the receive
 * path: the MBAP header (length, protocol id and, for a client, the unit id), then the PDU as a request (server) or
 * as the response to the report's request (client), then the client's check that the response answers its request.
 *
 * <p>The tolerances of the report apply as the library applies them. The check of a response against its request
 * lives in the client: its tests pass it as an {@link Exchange}. Without one, the replay stops at stage {@code pdu}.
 * Behaviour beyond decoding (policies, the data model, time limits) is tested in the repository that owns it.
 */
public final class AnomalyReplay {

    /** What the library does with the frame. {@link #stage()} is where it ended. */
    public sealed interface Outcome {

        String stage();

        /** Accepted; {@code stage} is the deepest stage reached. */
        record Decoded(String stage, String summary) implements Outcome {
        }

        /** Refused: a {@link DecodeException} (with its reason), or a check of the exchange (no reason). */
        record Refused(String stage, Optional<String> reason, String message) implements Outcome {
        }

        /** An unchecked exception escaped a decoder: always a library bug. */
        record Crashed(String stage, RuntimeException error) implements Outcome {
        }
    }

    /**
     * The client's check that a response answers its request. It takes PDUs, not decoded values: the codec package
     * is not exported to the tests of other modules.
     */
    @FunctionalInterface
    public interface Exchange {

        /**
         * @param request    the PDU of the request
         * @param response   the PDU of the response, as the client decoded it (without the bytes that a tolerance
         *                   removed)
         * @param tolerances the tolerance names of the report
         * @return why the response is refused, or empty when the client accepts it
         */
        Optional<String> refusal(byte[] request, byte[] response, Set<String> tolerances);
    }

    private AnomalyReplay() {
    }

    /** Replays the frame at fault, without a check of the exchange. */
    public static Outcome replay(AnomalyReport report) {
        return replay(report, null);
    }

    /**
     * Replays the frame at fault.
     *
     * @param exchange the client's check of a response against its request, or {@code null}
     */
    public static Outcome replay(AnomalyReport report, Exchange exchange) {
        String[] stage = {"mbap"};
        try {
            return run(report, exchange, stage);
        } catch (DecodeException e) {
            return new Outcome.Refused(stage[0], Optional.of(e.reason().name()), e.getMessage());
        } catch (RuntimeException e) {
            return new Outcome.Crashed(stage[0], e);
        }
    }

    private static Outcome run(AnomalyReport report, Exchange exchange, String[] stage) {
        AnomalyReport.Frame frame = report.frameAtFault();
        Set<String> tolerances = Set.copyOf(report.tolerances());
        byte[] pdu = frame.octets();
        if (frame.layer().equals("mbap")) {
            Mbap.Header header = Mbap.decodeHeader(frame.octets());
            if (frame.octets().length == 7) {
                return new Outcome.Decoded("mbap", "a header alone: " + header);
            }
            Mbap.Frame unitFrame = Mbap.decode(frame.octets());
            if (header.protocolId() != Mbap.PROTOCOL_ID && !tolerances.contains("PROTOCOL_ID")) {
                return new Outcome.Refused("mbap", Optional.empty(), "protocol id is not 0");
            }
            pdu = unitFrame.pdu().toByteArray();
            int unit = header.unitId().value();
            int asked = report.event().unit().orElse(UnitId.TCP_DIRECT.value());
            if (report.role().equals("client") && asked != UnitId.TCP_DIRECT.value() && unit != asked
                    && !tolerances.contains("UNIT_ID_MISMATCH")) {
                // The client checks the unit id before it decodes the PDU.
                return new Outcome.Refused("exchange", Optional.empty(),
                        "the reply is from unit " + unit + ", not " + asked);
            }
        }
        stage[0] = "pdu";
        if (report.role().equals("server")) {
            byte[] trimmed = Padding.trimRequest(pdu);
            boolean trim = trimmed.length < pdu.length && tolerances.contains("TRAILING_BYTES");
            ModbusRequest request = PduCodec.decodeRequest(trim ? trimmed : pdu);
            return new Outcome.Decoded("pdu", request.getClass().getSimpleName());
        }
        AnomalyReport.Frame sent = report.request().orElseThrow(() -> new IllegalArgumentException(
                "the report has no request: a client report needs the frame that the client sent"));
        ModbusRequest request = PduCodec.decodeRequest(sent.pdu());
        byte[] trimmed = Padding.trimResponse(pdu);
        boolean trim = trimmed.length < pdu.length && tolerances.contains("TRAILING_BYTES");
        byte[] used = trim ? trimmed : pdu;
        ModbusResponse response = PduCodec.decodeResponse(used, request.functionCode());
        if (response instanceof ModbusResponse.Failure failure) {
            return new Outcome.Decoded("pdu", "exception response " + failure.exceptionCode().value());
        }
        stage[0] = "exchange";
        if (exchange == null) {
            return new Outcome.Decoded("pdu", response.getClass().getSimpleName());
        }
        Optional<String> refusal = exchange.refusal(sent.pdu(), used, tolerances);
        if (refusal.isPresent()) {
            return new Outcome.Refused("exchange", Optional.empty(), refusal.get());
        }
        return new Outcome.Decoded("exchange", response.getClass().getSimpleName());
    }

    /** One line for a test message or a triage note. */
    public static String describe(Outcome outcome) {
        return switch (outcome) {
            case Outcome.Decoded d -> "decoded (deepest stage: " + d.stage() + "): " + d.summary();
            case Outcome.Refused f -> "refused at stage " + f.stage()
                    + f.reason().map(r -> ", reason " + r).orElse("") + ": " + f.message();
            case Outcome.Crashed c -> "unchecked exception at stage " + c.stage() + ": " + c.error();
        };
    }

    /** Whether the outcome is the one the fixture expects. A crash never matches. */
    public static boolean matches(AnomalyReport.Expected expected, Outcome outcome) {
        return switch (outcome) {
            case Outcome.Decoded d -> expected.outcome().equals("decoded")
                    && expected.stage().map(d.stage()::equals).orElse(true);
            case Outcome.Refused f -> expected.outcome().equals("refused")
                    && expected.stage().map(f.stage()::equals).orElse(true)
                    && expected.reason().map(r -> f.reason().map(r::equals).orElse(false)).orElse(true);
            case Outcome.Crashed c -> false;
        };
    }
}
