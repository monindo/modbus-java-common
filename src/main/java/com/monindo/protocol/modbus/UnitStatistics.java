package com.monindo.protocol.modbus;

import java.util.Map;

/**
 * The counters of one unit of a client or a server, since it was built. A value is an immutable copy.
 *
 * @param requests         requests sent to the unit (client) or received for it (server)
 * @param successes        requests with a normal answer
 * @param exceptionsByCode exception answers, by exception code
 * @param events           the diagnostic events that name the unit, by type
 */
public record UnitStatistics(long requests, long successes, Map<Integer, Long> exceptionsByCode,
        Map<DiagnosticEvent.Type, Long> events) {

    /** The counters of a unit that had no request: all are 0. */
    public static final UnitStatistics NONE = new UnitStatistics(0, 0, Map.of(), Map.of());

    /**
     * Creates the counters and copies the maps.
     *
     * @param requests         requests
     * @param successes        normal answers
     * @param exceptionsByCode exception answers
     * @param events           events
     */
    public UnitStatistics {
        exceptionsByCode = Map.copyOf(exceptionsByCode);
        events = Map.copyOf(events);
    }

    /**
     * Gives the number of events of one type.
     *
     * @param type the type
     * @return the count, 0 if no event of this type named the unit
     */
    public long count(DiagnosticEvent.Type type) {
        return events.getOrDefault(type, 0L);
    }
}
