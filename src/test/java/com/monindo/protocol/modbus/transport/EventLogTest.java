package com.monindo.protocol.modbus.transport;

import static org.assertj.core.api.Assertions.assertThat;

import com.monindo.protocol.modbus.DiagnosticEvent;
import com.monindo.protocol.modbus.kb.Requirement;
import com.monindo.protocol.modbus.support.LogCapture;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

class EventLogTest {

    private enum Flag { SOME_FAULT }

    @Test
    void aRefusalAndAnAcceptanceNameTheFlag() {
        try (LogCapture log = new LogCapture(); Events events = new Events(null)) {
            events.rejected(DiagnosticEvent.Type.UNEXPECTED_REPLY, null, "10.0.0.1:502", "odd reply", Flag.SOME_FAULT);
            events.tolerated(null, "10.0.0.1:502", "odd reply", Flag.SOME_FAULT);
            assertThat(log.lines()).containsExactly(
                    "WARNING modbus UNEXPECTED_REPLY 10.0.0.1:502: odd reply "
                            + "[refused by strict mode. To accept it, add .tolerate(Flag.SOME_FAULT) to the builder]",
                    "WARNING modbus FAULT_TOLERATED 10.0.0.1:502: accepted by Flag.SOME_FAULT: odd reply");
            assertThat(events.statistics().count(DiagnosticEvent.Type.FAULT_TOLERATED)).isOne();
        }
    }

    @Test
    @Tag("security")
    @Requirement("SEC-LOG-001")
    void peerBytesStayOutAndAFloodIsCut() {
        try (LogCapture log = new LogCapture(); Events events = new Events(null)) {
            for (int i = 0; i < 1000; i++) {
                events.emit(DiagnosticEvent.Type.MALFORMED_FRAME, "peer",
                        "TRUNCATED: too short (3 bytes: 010203)");
            }
            assertThat(log.lines()).hasSize(EventLog.LINES)
                    .allMatch(line -> line.equals("WARNING modbus MALFORMED_FRAME peer: TRUNCATED: too short"));
            assertThat(events.statistics().count(DiagnosticEvent.Type.MALFORMED_FRAME)).isEqualTo(1000);
        }
    }
}
