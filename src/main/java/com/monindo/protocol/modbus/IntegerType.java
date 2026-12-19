package com.monindo.protocol.modbus;

/**
 * The integer that a device stores in its registers for a value with decimals.
 *
 * <p>Many devices send a value such as 23.45 as the integer 2345, and the manual gives the number of decimals.
 * {@link RegisterValues#getDecimal(int, IntegerType, WordOrder, int)} reads such a value, and
 * {@link RegisterValues.Builder#putDecimal(java.math.BigDecimal, IntegerType, WordOrder, int)} writes it.
 */
public enum IntegerType {
    /** Signed, one register: -32768 to 32767. */
    INT16(1, Short.MIN_VALUE, Short.MAX_VALUE),
    /** Unsigned, one register: 0 to 65535. */
    UINT16(1, 0, 0xFFFF),
    /** Signed, two registers: -2147483648 to 2147483647. */
    INT32(2, Integer.MIN_VALUE, Integer.MAX_VALUE),
    /** Unsigned, two registers: 0 to 4294967295. */
    UINT32(2, 0, 0xFFFF_FFFFL),
    /** Signed, four registers: the range of a {@code long}. */
    INT64(4, Long.MIN_VALUE, Long.MAX_VALUE);

    private final int registers;
    private final long min;
    private final long max;

    IntegerType(int registers, long min, long max) {
        this.registers = registers;
        this.min = min;
        this.max = max;
    }

    /**
     * Gives the number of registers that the integer fills.
     *
     * @return 1, 2 or 4
     */
    public int registers() {
        return registers;
    }

    long min() {
        return min;
    }

    long max() {
        return max;
    }
}
