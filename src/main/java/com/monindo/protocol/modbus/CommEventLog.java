package com.monindo.protocol.modbus;

/**
 * The answer of Get Comm Event Log (function 12), section 6.10 of the application protocol specification: the
 * counters of a serial line device and its last communication events, one byte each.
 *
 * @param status       0, or 65535 while the device is busy
 * @param eventCount   0 to 65535
 * @param messageCount 0 to 65535
 * @param events       0 to 64 event bytes, most recent first
 */
public record CommEventLog(int status, int eventCount, int messageCount, DataBytes events) {

    /**
     * Creates the answer.
     *
     * @param status       0 or 65535
     * @param eventCount   0 to 65535
     * @param messageCount 0 to 65535
     * @param events       at most 64 bytes
     * @throws IllegalArgumentException if a field is out of range
     */
    public CommEventLog {
        if (status != 0 && status != 0xFFFF || eventCount < 0 || eventCount > 0xFFFF || messageCount < 0
                || messageCount > 0xFFFF || events.length() > 64) {
            throw new IllegalArgumentException("comm event log field out of range");
        }
    }
}
