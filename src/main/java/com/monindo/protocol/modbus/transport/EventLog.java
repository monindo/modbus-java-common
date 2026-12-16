package com.monindo.protocol.modbus.transport;

import com.monindo.protocol.modbus.DiagnosticEvent;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Writes events to {@link System.Logger}. A peer can cause events without end, so each kind of line is limited to
 * {@value #LINES} lines in a window of one minute. The counters stay exact.
 */
final class EventLog {

    static final String NAME = "com.monindo.protocol.modbus";
    static final int LINES = 10;

    private static final long WINDOW_NANOS = 60_000_000_000L;
    /** The input bytes that a decoding failure shows: they stay out of the log. */
    private static final Pattern PEER_BYTES = Pattern.compile(" \\(\\d+ bytes: [0-9a-f.]*\\)");

    private final System.Logger logger = System.getLogger(NAME);
    private final Map<String, Window> windows = new HashMap<>();

    private static final class Window {
        private long start;
        private int written;
        private long suppressed;
    }

    void write(DiagnosticEvent.Type type, String peer, String detail, String kind) {
        System.Logger.Level level = level(type);
        if (!logger.isLoggable(level)) {
            return;
        }
        long skipped;
        synchronized (windows) {
            long now = System.nanoTime();
            Window window = windows.computeIfAbsent(kind, k -> {
                Window created = new Window();
                created.start = now;
                return created;
            });
            if (now - window.start >= WINDOW_NANOS) {
                window.start = now;
                window.written = 0;
            }
            if (window.written >= LINES) {
                window.suppressed++;
                return;
            }
            window.written++;
            skipped = window.suppressed;
            window.suppressed = 0;
        }
        StringBuilder line = new StringBuilder("modbus ").append(type);
        if (!peer.isEmpty()) {
            line.append(' ').append(peer);
        }
        line.append(": ").append(PEER_BYTES.matcher(detail).replaceAll(""));
        if (skipped > 0) {
            line.append(" (").append(skipped).append(" similar lines not written)");
        }
        logger.log(level, line.toString());
    }

    private static System.Logger.Level level(DiagnosticEvent.Type type) {
        return switch (type) {
            case CONNECTED, DISCONNECTED, RECONNECTED -> System.Logger.Level.INFO;
            case RETRY -> System.Logger.Level.DEBUG;
            case MODEL_FAILURE -> System.Logger.Level.ERROR;
            case TIMEOUT, MALFORMED_FRAME, UNEXPECTED_REPLY, REQUEST_DENIED, CONNECTION_REJECTED, OVERLOAD,
                    RATE_LIMITED, TLS_HANDSHAKE_FAILED, FAULT_TOLERATED -> System.Logger.Level.WARNING;
        };
    }
}
