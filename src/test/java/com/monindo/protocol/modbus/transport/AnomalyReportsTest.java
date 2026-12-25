package com.monindo.protocol.modbus.transport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.monindo.protocol.modbus.DecodeException;
import com.monindo.protocol.modbus.DiagnosticEvent;
import com.monindo.protocol.modbus.anomaly.AnomalyLog;
import com.monindo.protocol.modbus.codec.Mbap;
import com.monindo.protocol.modbus.anomaly.AnomalyReplay;
import com.monindo.protocol.modbus.anomaly.AnomalyReport;
import com.monindo.protocol.modbus.kb.Requirement;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("security")
@Requirement("SEC-LOG-002")
class AnomalyReportsTest {

    private enum Tolerance { TRAILING_BYTES, PROTOCOL_ID }

    private final AtomicLong clock = new AtomicLong(1_000_000_000L);
    private final List<String> lines = new CopyOnWriteArrayList<>();

    private static byte[] hex(String text) {
        return HexFormat.of().parseHex(text.replace(" ", ""));
    }

    private AnomalyReports reports(String role, Set<Tolerance> tolerances) {
        return new AnomalyReports(role, tolerances, lines::add, clock::get);
    }

    private static AnomalyReports.Evidence clientDecode(String response) {
        return new AnomalyReports.Evidence(AnomalyReports.Stage.PDU, "tcp", AnomalyReports.address("10.1.2.3", 502),
                1, DecodeException.Reason.LENGTH_MISMATCH, List.of(), List.of(
                        new AnomalyReports.Frame(false, false, hex("03 0000 0002")),
                        new AnomalyReports.Frame(true, false, hex(response))));
    }

    private String line(int index) throws InterruptedException {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (lines.size() <= index && System.nanoTime() < end) {
            Thread.sleep(5);
        }
        assertThat(lines).hasSizeGreaterThan(index);
        return lines.get(index);
    }

    @Test
    void aReportIsOneLineThatAsksForAnIssueAndReplays() throws Exception {
        AnomalyReports reports = reports("client", Set.of(Tolerance.TRAILING_BYTES));
        reports.library("modbus-client", AnomalyReportsTest.class);
        String detail = reports.report(DiagnosticEvent.Type.MALFORMED_FRAME,
                "LENGTH_MISMATCH: declared length does not agree with the content (5 bytes: 0305010203)",
                clientDecode("03 05 0102 03"));
        assertThat(detail).matches(".*\\(5 bytes: 0305010203\\) \\(report [0-9a-f]{8}\\)");
        String line = line(0);
        String id = detail.substring(detail.length() - 9, detail.length() - 1);
        assertThat(line).startsWith("Modbus anomaly report " + id + " (MALFORMED_FRAME). Please report it: open "
                + "https://github.com/monindo/modbus-java-client/issues/new?template=protocol-anomaly.yml&title="
                + "Protocol+anomaly+pdu%2FMALFORMED_FRAME%2Fread-holding-registers%2F")
                .contains(" and paste this whole line (texts, file records and addresses are removed). {")
                .doesNotContain("10.1.2.3").doesNotContain("\n");
        AnomalyReport report = AnomalyLog.parse(line);
        assertThat(report.id()).isEqualTo(id);
        assertThat(report.signature()).startsWith("pdu/MALFORMED_FRAME/read-holding-registers/");
        assertThat(report.security()).isFalse();
        assertThat(report.role()).isEqualTo("client");
        assertThat(report.transport()).isEqualTo("tcp");
        assertThat(report.tolerances()).containsExactly("TRAILING_BYTES");
        assertThat(report.event().frame()).isOne();
        assertThat(report.event().message())
                .isEqualTo("LENGTH_MISMATCH: declared length does not agree with the content");
        assertThat(report.event().reason()).contains("LENGTH_MISMATCH");
        assertThat(report.event().function()).hasValue(3);
        assertThat(report.event().unit()).hasValue(1);
        assertThat(line).contains("\"peer\":{\"address\":\"192.0.2.10:502\"}");
        assertThat(report.frames()).extracting(AnomalyReport.Frame::dir).containsExactly("out", "in");
        AnomalyReplay.Outcome outcome = AnomalyReplay.replay(report);
        assertThat(outcome).isInstanceOf(AnomalyReplay.Outcome.Refused.class);
        assertThat(((AnomalyReplay.Outcome.Refused) outcome).reason()).contains("LENGTH_MISMATCH");
    }

    @Test
    void theSameAnomalyIsReportedOnceAnHourWithItsCount() throws Exception {
        AnomalyReports reports = reports("client", Set.of());
        String first = reports.report(DiagnosticEvent.Type.MALFORMED_FRAME, "TRUNCATED: short 1",
                clientDecode("03 05"));
        String again = reports.report(DiagnosticEvent.Type.MALFORMED_FRAME, "TRUNCATED: short 2",
                clientDecode("03 06"));
        assertThat(again).endsWith(first.substring(first.indexOf("(report")));
        line(0);
        clock.addAndGet(AnomalyReports.REPEAT_NANOS);
        String later = reports.report(DiagnosticEvent.Type.MALFORMED_FRAME, "TRUNCATED: short 3",
                clientDecode("03 07"));
        assertThat(later).doesNotEndWith(first.substring(first.indexOf("(report")));
        assertThat(line(1)).endsWith(",\"occurrences\":3}");
        assertThat(lines).hasSize(2);
    }

    @Test
    void aMinuteHoldsTenReportsAndTheAnomaliesKeptAreBounded() throws Exception {
        AnomalyReports reports = reports("server", Set.of());
        List<String> details = new ArrayList<>();
        for (int i = 0; i < AnomalyReports.REPORTS_PER_MINUTE + 5; i++) {
            details.add(reports.report(DiagnosticEvent.Type.MALFORMED_FRAME, "fault " + "x".repeat(i),
                    serverDecode("03 00")));
        }
        assertThat(details.subList(0, AnomalyReports.REPORTS_PER_MINUTE)).allMatch(d -> d.contains("(report "));
        assertThat(details.subList(AnomalyReports.REPORTS_PER_MINUTE, details.size()))
                .noneMatch(d -> d.contains("(report "));
        line(AnomalyReports.REPORTS_PER_MINUTE - 1);
        // An anomaly already seen, due again but out of budget, keeps its id.
        clock.addAndGet(AnomalyReports.REPEAT_NANOS);
        for (int i = 0; i < AnomalyReports.REPORTS_PER_MINUTE; i++) {
            reports.report(DiagnosticEvent.Type.MALFORMED_FRAME, "other " + "y".repeat(i), serverDecode("03 00"));
        }
        assertThat(reports.report(DiagnosticEvent.Type.MALFORMED_FRAME, "fault ", serverDecode("03 00")))
                .isEqualTo("fault " + details.get(0).substring(details.get(0).indexOf(" (report")));
        // The table of anomalies is full: a new one is not reported until the restart.
        for (int i = 0; i < AnomalyReports.MAX_SIGNATURES; i++) {
            clock.addAndGet(TimeUnit.MINUTES.toNanos(1));
            reports.report(DiagnosticEvent.Type.MALFORMED_FRAME, "z".repeat(i + 1), serverDecode("03 00"));
        }
        clock.addAndGet(TimeUnit.MINUTES.toNanos(1));
        assertThat(reports.report(DiagnosticEvent.Type.MALFORMED_FRAME, "brand new", serverDecode("03 00")))
                .isEqualTo("brand new");
    }

    private static AnomalyReports.Evidence serverDecode(String request) {
        return new AnomalyReports.Evidence(AnomalyReports.Stage.PDU, "rtu", AnomalyReports.address(null, -1), 7,
                DecodeException.Reason.TRUNCATED, List.of(),
                List.of(new AnomalyReports.Frame(true, false, hex(request))));
    }

    @Test
    void anUncheckedExceptionAsksForPrivateDisclosure() throws Exception {
        AnomalyReports reports = reports("server", Set.of());
        RuntimeException crash = new IllegalStateException("secret 1234");
        AnomalyReports.Evidence evidence = new AnomalyReports.Evidence(AnomalyReports.Stage.PDU, "tls",
                AnomalyReports.address("fe80::1", -1), 1, null, AnomalyReports.libraryFrames(crash),
                List.of(new AnomalyReports.Frame(true, true, hex("0001 0000 0003 01 03 00"))));
        reports.report(DiagnosticEvent.Type.MALFORMED_FRAME, "decoder failure", evidence);
        String line = line(0);
        assertThat(line).contains("(MALFORMED_FRAME): possible security issue in the library. Do not open a public "
                + "issue: send this whole line privately, as https://github.com/monindo/modbus-java-server/security/"
                + "policy says. {").doesNotContain("issues/new").doesNotContain("secret");
        AnomalyReport report = AnomalyLog.parse(line);
        assertThat(report.security()).isTrue();
        assertThat(report.event().site()).contains("AnomalyReportsTest.anUncheckedExceptionAsksForPrivateDisclosure");
        assertThat(line).contains("\"address\":\"[2001:db8::a]\"");
        // An exception without library frames still gives the private variant.
        RuntimeException bare = new RuntimeException();
        bare.setStackTrace(new StackTraceElement[] {new StackTraceElement("java.Lang", "m", "f", 1)});
        reports.report(DiagnosticEvent.Type.MALFORMED_FRAME, "decoder failure 2",
                new AnomalyReports.Evidence(AnomalyReports.Stage.PDU, "tls", null, -1, null, AnomalyReports.libraryFrames(bare),
                        List.of(new AnomalyReports.Frame(true, false, hex("03")))));
        AnomalyReport second = AnomalyLog.parse(line(1));
        assertThat(second.event().site()).contains("unknown.site");
        assertThat(second.event().unit()).isEmpty();
        assertThat(line(1)).doesNotContain("\"peer\"");
    }

    @Test
    void theIdentityOfTheDeviceSeparatesVendorsAndStaysPrintable() throws Exception {
        AnomalyReports reports = reports("client", Set.of());
        AnomalyReports.PeerIdentity acme = new AnomalyReports.PeerIdentity("ACME\n", null, "1.0")
                .merge(new AnomalyReports.PeerIdentity(null, "X-" + "9".repeat(80), null));
        reports.identities(unit -> unit == 1 ? acme : null);
        String a = reports.report(DiagnosticEvent.Type.MALFORMED_FRAME, "fault", clientDecode("03 05"));
        reports.identities(unit -> null);
        String b = reports.report(DiagnosticEvent.Type.MALFORMED_FRAME, "fault", clientDecode("03 05"));
        assertThat(a).isNotEqualTo(b);
        String line = line(0).contains("ACME") ? line(0) : line(1);
        assertThat(line).contains("\"vendorName\":\"ACME?\"", "\"revision\":\"1.0\"",
                "\"productCode\":\"X-" + "9".repeat(62) + "\"");
        AnomalyLog.parse(line);
    }

    @Test
    void aReportNeedsAReceivedFrame() {
        AnomalyReports reports = reports("client", Set.of());
        AnomalyReports.Evidence sentOnly = new AnomalyReports.Evidence(AnomalyReports.Stage.EXCHANGE, "tcp", null,
                -1, null, List.of(), List.of(new AnomalyReports.Frame(false, false, hex("03 0000 0001")),
                        new AnomalyReports.Frame(true, false, new byte[0])));
        assertThat(reports.report(DiagnosticEvent.Type.UNEXPECTED_REPLY, "odd", sentOnly)).isEqualTo("odd");
        assertThat(lines).isEmpty();
    }

    @Test
    void theFramesAreCopiedAndAHeaderAloneHasNoFunction() throws Exception {
        AnomalyReports reports = reports("server", Set.of(Tolerance.PROTOCOL_ID));
        byte[] header = hex("0001 0000 0000 01");
        AnomalyReports.Evidence evidence = new AnomalyReports.Evidence(AnomalyReports.Stage.MBAP, "tcp",
                AnomalyReports.address("10.0.0.9", 40000), -1, DecodeException.Reason.LENGTH_MISMATCH, List.of(),
                List.of(new AnomalyReports.Frame(true, true, header)));
        header[6] = 9;
        reports.report(DiagnosticEvent.Type.MALFORMED_FRAME, "LENGTH_MISMATCH: length field", evidence);
        AnomalyReport report = AnomalyLog.parse(line(0));
        assertThat(report.signature()).startsWith("mbap/MALFORMED_FRAME/-/");
        assertThat(report.event().function()).isEmpty();
        assertThat(report.frameAtFault().octets()).isEqualTo(hex("0001 0000 0000 01"));
        assertThat(AnomalyReplay.replay(report)).isInstanceOf(AnomalyReplay.Outcome.Refused.class);
    }

    @Test
    void aFailingSinkLosesTheLineOnly() throws Exception {
        List<String> kept = new CopyOnWriteArrayList<>();
        AnomalyReports reports = new AnomalyReports("server", Set.of(), line -> {
            if (kept.isEmpty() && !line.contains("second")) {
                kept.add("failed");
                throw new IllegalStateException("log down");
            }
            kept.add(line);
        }, clock::get);
        reports.report(DiagnosticEvent.Type.MALFORMED_FRAME, "first", serverDecode("03"));
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (kept.isEmpty() && System.nanoTime() < end) {
            Thread.sleep(5);
        }
        reports.report(DiagnosticEvent.Type.MALFORMED_FRAME, "second", serverDecode("03"));
        while (kept.size() < 2 && System.nanoTime() < end) {
            Thread.sleep(5);
        }
        assertThat(kept).hasSize(2).first().isEqualTo("failed");
    }

    @Test
    void eventsAddTheReportIdAndTheHintWhenReportsAreOn() throws Exception {
        try (Events events = new Events(null); AnomalyLog log = AnomalyLog.capture()) {
            List<String> asked = new ArrayList<>();
            String off = events.anomaly(DiagnosticEvent.Type.UNEXPECTED_REPLY, null, "peer", "odd", null, () -> {
                asked.add("evidence");
                return clientDecode("03 05");
            });
            assertThat(off).isEqualTo("odd");
            assertThat(asked).isEmpty();
            assertThat(events.anomalyReportsOn()).isFalse();
            events.anomalyIdentities(unit -> null); // nothing to do while the reports are off
            events.anomalyReports("client", Set.of(Tolerance.PROTOCOL_ID), AnomalyReportsTest.class);
            assertThat(events.anomalyReportsOn()).isTrue();
            events.anomalyIdentities(unit -> new AnomalyReports.PeerIdentity("ACME", null, null));
            String on = events.anomaly(DiagnosticEvent.Type.UNEXPECTED_REPLY, null, "peer", "odd", Tolerance.PROTOCOL_ID,
                    () -> clientDecode("03 05"));
            assertThat(on).matches("odd \\(report [0-9a-f]{8}\\)");
            assertThat(log.report(0).event().kind()).isEqualTo("UNEXPECTED_REPLY");
            assertThat(log.line(0)).contains("\"modbus-client\":\"unknown\"", "\"vendorName\":\"ACME\"");
            assertThat(events.statistics().count(DiagnosticEvent.Type.UNEXPECTED_REPLY)).isEqualTo(2);
        }
    }

    @Test
    void aReceivedUnitIsKeptWholeAndADecoderBugIsReportedThenThrownAgain() throws Exception {
        byte[] adu = hex("1234 0007 0004 11 2b 0e 01");
        AnomalyReports.Frame frame = AnomalyReports.received(Mbap.decode(adu));
        assertThat(frame.received()).isTrue();
        assertThat(frame.mbap()).isTrue();
        assertThat(frame.octets()).isEqualTo(adu);
        try (Events events = new Events(null); AnomalyLog log = AnomalyLog.capture()) {
            events.anomalyReports("server", Set.of(), AnomalyReportsTest.class);
            AnomalyReports.Evidence evidence = new AnomalyReports.Evidence(AnomalyReports.Stage.PDU, "tcp", null, 17,
                    null, List.of(), List.of(frame));
            assertThat(events.decoding(() -> "fine", null, "peer", e -> evidence)).isEqualTo("fine");
            DecodeException refused = DecodeException.of(DecodeException.Reason.TRUNCATED, "short", adu);
            assertThatThrownBy(() -> events.decoding(() -> {
                throw refused;
            }, null, "peer", e -> evidence)).isSameAs(refused);
            IllegalStateException bug = new IllegalStateException("bug");
            assertThatThrownBy(() -> events.decoding(() -> {
                throw bug;
            }, null, "peer", e -> new AnomalyReports.Evidence(AnomalyReports.Stage.PDU, "tcp", null, 17, null,
                    AnomalyReports.libraryFrames(e), List.of(frame)))).isInstanceOf(IllegalStateException.class)
                    .hasCause(bug);
            AnomalyReport report = log.report(0);
            assertThat(report.security()).isTrue();
            assertThat(report.event().message()).isEqualTo("decoder failure: java.lang.IllegalStateException");
            assertThat(report.frameAtFault().octets()).isEqualTo(hex("1234 0007 0004 11 2b 0e 01"));
            assertThat(events.statistics().count(DiagnosticEvent.Type.MALFORMED_FRAME)).isOne();
        }
    }

    @Test
    void redactedRangesAreListedAndTextsAreCutAndEscaped() throws Exception {
        AnomalyReports reports = reports("client", Set.of());
        reports.identities(unit -> new AnomalyReports.PeerIdentity("Caf\u00e9", "", null));
        String detail = "odd \"quoted\" \\ value " + "w".repeat(400);
        reports.report(DiagnosticEvent.Type.MALFORMED_FRAME, detail, new AnomalyReports.Evidence(
                AnomalyReports.Stage.PDU, "ascii", null, 3, DecodeException.Reason.TRUNCATED, List.of(), List.of(
                        new AnomalyReports.Frame(false, false, hex("2b 0e 01 00")),
                        new AnomalyReports.Frame(true, false, hex("2b 0e 01 81 00 00 01 00 04 41434d45 00")))));
        String line = line(0);
        AnomalyReport report = AnomalyLog.parse(line);
        assertThat(report.frameAtFault().redacted()).containsExactly(new AnomalyReport.Redaction(9, 4, "text"));
        assertThat(report.event().message()).hasSize(300).startsWith("odd \"quoted\" \\ value w");
        assertThat(line).contains("\"peer\":{\"vendorName\":\"Caf?\"}").doesNotContain("ACME");
        AnomalyReports.PeerIdentity old = new AnomalyReports.PeerIdentity("A", "B", "C");
        assertThat(old.merge(new AnomalyReports.PeerIdentity(null, null, null))).isEqualTo(old);
        assertThat(old.merge(new AnomalyReports.PeerIdentity("D", "E", "F")))
                .isEqualTo(new AnomalyReports.PeerIdentity("D", "E", "F"));
    }

    @Test
    void theStackKeepsSixteenLibraryFrames() throws Exception {
        AnomalyReports reports = reports("server", Set.of());
        RuntimeException deep = new IllegalStateException();
        StackTraceElement[] frames = new StackTraceElement[20];
        for (int i = 0; i < frames.length; i++) {
            frames[i] = new StackTraceElement("com.monindo.protocol.modbus.codec.Deep", "level" + i, "Deep.java", i);
        }
        deep.setStackTrace(frames);
        reports.report(DiagnosticEvent.Type.MALFORMED_FRAME, "decoder failure", new AnomalyReports.Evidence(
                AnomalyReports.Stage.PDU, "tcp", null, -1, null, AnomalyReports.libraryFrames(deep),
                List.of(new AnomalyReports.Frame(true, false, hex("03")))));
        String line = line(0);
        AnomalyLog.parse(line);
        assertThat(line).contains("\"site\":\"Deep.level0\"", "Deep.level15:15").doesNotContain("level16");
    }

    @Test
    void aBlockedLogLosesTheLinesThatDoNotFit() throws Exception {
        java.util.concurrent.CountDownLatch release = new java.util.concurrent.CountDownLatch(1);
        List<String> kept = new CopyOnWriteArrayList<>();
        AnomalyReports reports = new AnomalyReports("server", Set.of(), line -> {
            try {
                release.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            kept.add(line);
        }, clock::get);
        for (int minute = 0; minute < 3; minute++) {
            for (int i = 0; i < AnomalyReports.REPORTS_PER_MINUTE; i++) {
                reports.report(DiagnosticEvent.Type.MALFORMED_FRAME, "m" + minute + "x".repeat(i),
                        serverDecode("03"));
            }
            clock.addAndGet(TimeUnit.MINUTES.toNanos(1));
        }
        release.countDown();
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (kept.size() <= AnomalyReports.REPORTS_PER_MINUTE && System.nanoTime() < end) {
            Thread.sleep(5);
        }
        Thread.sleep(50);
        assertThat(kept).hasSizeBetween(AnomalyReports.REPORTS_PER_MINUTE,
                AnomalyReports.REPORTS_PER_MINUTE + 1);
    }

    @Test
    void namesAndVersions() {
        assertThat(AnomalyReports.functionName(23)).isEqualTo("read-write-multiple-registers");
        assertThat(AnomalyReports.functionName(65)).isEqualTo("function-65");
        assertThat(AnomalyReports.address("plc.example", -1)).isEqualTo("192.0.2.10");
        assertThat(AnomalyReports.sanitize("a\u00e9\u0007b")).isEqualTo("a??b");
        assertThat(AnomalyReports.version(String.class)).matches("[0-9].*");
        assertThat(AnomalyReports.version(AnomalyReportsTest.class)).isEqualTo("unknown");
        assertThat(Optional.of(AnomalyReports.sha256(new byte[0])))
                .contains("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855");
    }
}
