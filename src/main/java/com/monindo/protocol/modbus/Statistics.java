package com.monindo.protocol.modbus;

import java.util.Map;

/**
 * The counters of a client or a server, since it was built. A {@code Statistics} value is a copy: it does not change
 * when the counters change. Call {@code statistics()} again to get the new values.
 *
 * @param requests            requests sent (client) or received (server)
 * @param successes           requests with a normal answer
 * @param exceptionsByCode    exception answers, by exception code
 * @param events              diagnostic events, by type
 * @param droppedEvents       events that a slow listener did not get
 * @param serialChecksumErrors serial frames that failed their check
 * @param serialDiscardedBytes serial bytes that belong to no frame
 */
public record Statistics(long requests, long successes, Map<Integer, Long> exceptionsByCode,
        Map<DiagnosticEvent.Type, Long> events, long droppedEvents, long serialChecksumErrors,
        long serialDiscardedBytes) {

    /**
     * Creates the counters and copies the maps.
     *
     * @param requests             requests
     * @param successes            normal answers
     * @param exceptionsByCode     exception answers
     * @param events               events
     * @param droppedEvents        dropped events
     * @param serialChecksumErrors failed serial frames
     * @param serialDiscardedBytes discarded serial bytes
     */
    public Statistics {
        exceptionsByCode = Map.copyOf(exceptionsByCode);
        events = Map.copyOf(events);
    }

    /**
     * Gives the number of events of one type.
     *
     * @param type the type
     * @return the count, 0 if no event of this type occurred
     */
    public long count(DiagnosticEvent.Type type) {
        return events.getOrDefault(type, 0L);
    }
}
