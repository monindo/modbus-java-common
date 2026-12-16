package com.monindo.protocol.modbus;

/**
 * The answer of Get Comm Event Counter (11).
 *
 * @param status     0, or 65535 while the device is busy
 * @param eventCount 0 to 65535
 */
public record CommEventCounter(int status, int eventCount) {

    /**
     * Validates the fields.
     *
     * @param status     0 or 65535
     * @param eventCount 0 to 65535
     */
    public CommEventCounter {
        if (status != 0 && status != 0xFFFF || eventCount < 0 || eventCount > 0xFFFF) {
            throw new IllegalArgumentException("comm event counter field out of range");
        }
    }
}
