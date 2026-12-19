package com.monindo.protocol.modbus;

/**
 * The answer of Get Comm Event Counter (function 11), section 6.9 of the application protocol specification. A
 * serial line device counts each message that it handles with success.
 *
 * @param status     0, or 65535 while the device is busy
 * @param eventCount 0 to 65535
 */
public record CommEventCounter(int status, int eventCount) {

    /**
     * Creates the answer.
     *
     * @param status     0 or 65535
     * @param eventCount 0 to 65535
     * @throws IllegalArgumentException if a field is out of range
     */
    public CommEventCounter {
        if (status != 0 && status != 0xFFFF || eventCount < 0 || eventCount > 0xFFFF) {
            throw new IllegalArgumentException("comm event counter field out of range");
        }
    }
}
