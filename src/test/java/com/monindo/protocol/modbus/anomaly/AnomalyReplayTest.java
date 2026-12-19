package com.monindo.protocol.modbus.anomaly;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AnomalyReplayTest {

    /** A frame of a hand-made report: direction, layer and octets in hexadecimal. */
    private static String frame(String dir, String layer, String hex) {
        String h = hex.replace(" ", "");
        return "{\"dir\":\"" + dir + "\",\"layer\":\"" + layer + "\",\"hex\":\"" + h + "\",\"sha256\":\""
                + AnomalyReport.sha256(HexFormat.of().parseHex(h)) + "\",\"redacted\":[]}";
    }

    private static String report(String role, String tolerances, String event, String... frames) {
        return "{\"schema\":\"modbus-anomaly/1\",\"id\":\"0123abcd\",\"signature\":\"pdu/MALFORMED_FRAME/x/0000\","
                + "\"security\":false,\"time\":\"2026-12-17T10:00:00Z\",\"library\":{\"modbus-common\":\"0.1.2\"},"
                + "\"java\":\"25\",\"os\":\"Linux\",\"role\":\"" + role + "\",\"transport\":\"tcp\","
                + "\"tolerances\":[" + tolerances + "],\"event\":{" + event + "},\"frames\":["
                + String.join(",", frames) + "],\"occurrences\":1}";
    }

    private static AnomalyReplay.Outcome server(String tolerances, String layer, String hex) {
        return AnomalyReplay.replay(AnomalyReport.parse(report("server", tolerances,
                "\"kind\":\"MALFORMED_FRAME\",\"stage\":\"pdu\",\"frame\":0,\"message\":\"m\"",
                frame("in", layer, hex)), false));
    }

    private static AnomalyReplay.Outcome client(String tolerances, int unit, String request, String layer,
            String response, AnomalyReplay.Exchange exchange) {
        return AnomalyReplay.replay(AnomalyReport.parse(report("client", tolerances,
                "\"kind\":\"MALFORMED_FRAME\",\"stage\":\"pdu\",\"frame\":1,\"message\":\"m\",\"unit\":" + unit,
                frame("out", "pdu", request), frame("in", layer, response)), false), exchange);
    }

    @Test
    void aServerReplaysTheRequest() {
        assertThat(server("", "pdu", "03 0000 0001")).isEqualTo(new AnomalyReplay.Outcome.Decoded("pdu",
                "ReadHoldingRegisters"));
        AnomalyReplay.Outcome padded = server("", "pdu", "03 0000 0001 00");
        assertThat(padded).isInstanceOf(AnomalyReplay.Outcome.Refused.class);
        assertThat(((AnomalyReplay.Outcome.Refused) padded).reason()).contains("TRAILING_BYTES");
        assertThat(server("\"TRAILING_BYTES\"", "pdu", "03 0000 0001 00").stage()).isEqualTo("pdu");
        assertThat(server("", "mbap", "0001 0000 0006 01 03 0000 0001")).isInstanceOf(
                AnomalyReplay.Outcome.Decoded.class);
        assertThat(server("", "mbap", "0001 0000 0000 01")).isEqualTo(new AnomalyReplay.Outcome.Refused("mbap",
                Optional.of("LENGTH_MISMATCH"), ((AnomalyReplay.Outcome.Refused) server("", "mbap",
                        "0001 0000 0000 01")).message()));
        assertThat(server("", "mbap", "0001 0000 0006 01")).isInstanceOf(AnomalyReplay.Outcome.Decoded.class);
        assertThat(server("", "mbap", "0001 0007 0006 01 03 0000 0001")).isEqualTo(
                new AnomalyReplay.Outcome.Refused("mbap", Optional.empty(), "protocol id is not 0"));
        assertThat(server("\"PROTOCOL_ID\"", "mbap", "0001 0007 0006 01 03 0000 0001").stage()).isEqualTo("pdu");
    }

    @Test
    void aClientReplaysTheResponseToItsRequest() {
        String read = "03 0000 0002";
        assertThat(client("", 1, read, "pdu", "03 04 0001 0002", null)).isEqualTo(
                new AnomalyReplay.Outcome.Decoded("pdu", "ReadHoldingRegisters"));
        assertThat(client("", 1, read, "pdu", "83 02", null)).isEqualTo(
                new AnomalyReplay.Outcome.Decoded("pdu", "exception response 2"));
        assertThat(client("", 1, read, "pdu", "03 05 0001 0002", null)).isInstanceOf(
                AnomalyReplay.Outcome.Refused.class);
        assertThat(client("", 1, read, "pdu", "03 04 0001 0002 00", null).stage()).isEqualTo("pdu");
        assertThat(client("\"TRAILING_BYTES\"", 1, read, "pdu", "03 04 0001 0002 00", null)).isInstanceOf(
                AnomalyReplay.Outcome.Decoded.class);
        String other = "0001 0000 0007 02 03 04 0001 0002";
        assertThat(client("", 1, read, "mbap", other, null)).isEqualTo(new AnomalyReplay.Outcome.Refused(
                "exchange", Optional.empty(), "the reply is from unit 2, not 1"));
        assertThat(client("\"UNIT_ID_MISMATCH\"", 1, read, "mbap", other, null).stage()).isEqualTo("pdu");
        assertThat(client("", 255, read, "mbap", other, null).stage()).isEqualTo("pdu");
        AnomalyReplay.Exchange refuse = (q, r, t) -> Optional.of("too many registers");
        assertThat(client("", 1, read, "pdu", "03 04 0001 0002", refuse)).isEqualTo(
                new AnomalyReplay.Outcome.Refused("exchange", Optional.empty(), "too many registers"));
        AnomalyReplay.Exchange accept = (q, r, t) -> {
            assertThat(r).isEqualTo(HexFormat.of().parseHex("0304" + "00010002"));
            return Optional.empty();
        };
        assertThat(client("", 1, read, "pdu", "03 04 0001 0002", accept).stage()).isEqualTo("exchange");
        AnomalyReplay.Exchange crash = (q, r, t) -> {
            throw new IllegalStateException("bug");
        };
        AnomalyReplay.Outcome crashed = client("", 1, read, "pdu", "03 04 0001 0002", crash);
        assertThat(crashed).isInstanceOf(AnomalyReplay.Outcome.Crashed.class);
        assertThat(AnomalyReplay.describe(crashed)).startsWith("unchecked exception at stage exchange");
    }

    @Test
    void outcomesMatchTheExpectedOnes() {
        AnomalyReport.Expected refusedPdu = new AnomalyReport.Expected("refused", Optional.of("pdu"),
                Optional.of("TRUNCATED"));
        AnomalyReplay.Outcome truncated = new AnomalyReplay.Outcome.Refused("pdu", Optional.of("TRUNCATED"), "m");
        assertThat(AnomalyReplay.matches(refusedPdu, truncated)).isTrue();
        assertThat(AnomalyReplay.matches(refusedPdu,
                new AnomalyReplay.Outcome.Refused("pdu", Optional.empty(), "m"))).isFalse();
        assertThat(AnomalyReplay.matches(refusedPdu, new AnomalyReplay.Outcome.Decoded("pdu", "s"))).isFalse();
        assertThat(AnomalyReplay.matches(new AnomalyReport.Expected("decoded", Optional.empty(), Optional.empty()),
                new AnomalyReplay.Outcome.Decoded("exchange", "s"))).isTrue();
        assertThat(AnomalyReplay.matches(new AnomalyReport.Expected("decoded", Optional.empty(), Optional.empty()),
                new AnomalyReplay.Outcome.Crashed("pdu", new IllegalStateException()))).isFalse();
        assertThat(AnomalyReplay.describe(truncated)).isEqualTo("refused at stage pdu, reason TRUNCATED: m");
    }

    @Test
    void theValidatorRefusesWhatTheLibraryDoesNotWrite() {
        String event = "\"kind\":\"MALFORMED_FRAME\",\"stage\":\"pdu\",\"frame\":0,\"message\":\"m\"";
        String good = report("server", "", event, frame("in", "pdu", "03"));
        assertThat(AnomalyReport.parse(good, false).frameAtFault().pdu()).containsExactly(3);
        assertThatThrownBy(() -> AnomalyReport.parse(good.replace("\"hex\":\"03\"", "\"hex\":\"04\""), false))
                .hasMessageStartingWith("frames[0].sha256");
        assertThatThrownBy(() -> AnomalyReport.parse(good.replace("\"os\"", "\"extra\":1,\"os\""), false))
                .hasMessage("report: unknown key \"extra\"");
        String withNote = good.substring(0, good.length() - 1) + ",\"note\":\"n\"}";
        assertThatThrownBy(() -> AnomalyReport.parse(withNote, false)).hasMessage("report: unknown key \"note\"");
        assertThat(AnomalyReport.parse(withNote, true).issue()).isEmpty();
        assertThatThrownBy(() -> AnomalyReport.parse(good.replace("\"dir\":\"in\"", "\"dir\":\"out\""), false))
                .hasMessageStartingWith("event.frame");
        assertThatThrownBy(() -> AnomalyReport.parse(good.replace("\"security\":false", "\"security\":true"),
                false)).hasMessageStartingWith("event.site");
        assertThatThrownBy(() -> AnomalyReport.parse(good.replace("\"m\"", "\"a\\nb\""), false))
                .hasMessageStartingWith("event.message");
        assertThatThrownBy(() -> AnomalyReport.parse("{", false)).hasMessageStartingWith("not valid JSON");
        String fixture = good.substring(0, good.length() - 1) + ",\"expected\":{\"outcome\":\"refused\"}}";
        assertThatThrownBy(() -> AnomalyReport.parse(fixture, true)).hasMessageStartingWith("expected.stage");
        String decodedWithReason = good.substring(0, good.length() - 1)
                + ",\"expected\":{\"outcome\":\"decoded\",\"reason\":\"TRUNCATED\"}}";
        assertThatThrownBy(() -> AnomalyReport.parse(decodedWithReason, true))
                .hasMessageStartingWith("expected.reason");
    }

    @Test
    void fixturesReplayAndAskForTheirExpectedOutcome(@TempDir Path dir) throws Throwable {
        String event = "\"kind\":\"MALFORMED_FRAME\",\"stage\":\"pdu\",\"frame\":0,\"message\":\"m\"";
        String body = report("server", "", event, frame("in", "pdu", "03 0000"));
        String issue = ",\"issue\":\"https://github.com/monindo/modbus-java-server/issues/1\"";
        Files.writeString(dir.resolve("a-0123abcd.json"), body.substring(0, body.length() - 1) + issue
                + ",\"expected\":{\"outcome\":\"refused\",\"stage\":\"pdu\",\"reason\":\"TRUNCATED\"}}",
                StandardCharsets.UTF_8);
        Files.writeString(dir.resolve("b-0123abcd.json"), body.substring(0, body.length() - 1) + issue + "}",
                StandardCharsets.UTF_8);
        Files.writeString(dir.resolve("c-ffffffff.json"), body, StandardCharsets.UTF_8);
        Files.writeString(dir.resolve("notes.txt"), "not a fixture", StandardCharsets.UTF_8);
        List<DynamicTest> tests = AnomalyFixtures.tests(dir, null).toList();
        assertThat(tests).extracting(DynamicTest::getDisplayName)
                .containsExactly("a-0123abcd.json", "b-0123abcd.json", "c-ffffffff.json");
        tests.get(0).getExecutable().execute();
        assertThatThrownBy(() -> tests.get(1).getExecutable().execute())
                .hasMessageContaining("no \"expected\" outcome yet. The library now gives: refused at stage pdu");
        assertThatThrownBy(() -> tests.get(2).getExecutable().execute())
                .hasMessageContaining("must end with the report id");
        assertThat(AnomalyFixtures.tests(dir.resolve("none"), null)).isEmpty();
        assertThat(AnomalyFixtures.dir().toString()).endsWith("anomalies");
        try (Stream<DynamicTest> own = AnomalyFixtures.tests(null)) {
            assertThat(own.collect(Collectors.toList())).isNotNull();
        }
    }
}
