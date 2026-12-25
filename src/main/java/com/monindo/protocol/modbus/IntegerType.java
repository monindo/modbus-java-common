package com.monindo.protocol.modbus;

import java.math.BigInteger;

/**
 * The integer that a device stores in its registers for a value with decimals.
 *
 * <p>Many devices send a value such as 23.45 as the integer 2345, and the manual gives the number of decimals.
 * {@link RegisterValues#getDecimal(int, IntegerType, WordOrder, int)} reads such a value, and
 * {@link RegisterValues.Builder#putDecimal(java.math.BigDecimal, IntegerType, WordOrder, int)} writes it.
 */
public enum IntegerType {
    /** Signed, one register: -32768 to 32767. */
    INT16(1, true),
    /** Unsigned, one register: 0 to 65535. */
    UINT16(1, false),
    /** Signed, two registers: -2147483648 to 2147483647. */
    INT32(2, true),
    /** Unsigned, two registers: 0 to 4294967295. */
    UINT32(2, false),
    /** Signed, four registers: the range of a {@code long}. */
    INT64(4, true),
    /** Unsigned, four registers: 0 to 18446744073709551615. */
    UINT64(4, false);

    private final int registers;
    private final boolean signed;

    IntegerType(int registers, boolean signed) {
        this.registers = registers;
        this.signed = signed;
    }

    /**
     * Gives the number of registers that the integer fills.
     *
     * @return 1, 2 or 4
     */
    public int registers() {
        return registers;
    }

    /** Tells if the integer can hold the value. */
    boolean holds(BigInteger value) {
        int bits = Short.SIZE * registers;
        return signed ? value.bitLength() < bits : value.signum() >= 0 && value.bitLength() <= bits;
    }

    /** The value of the lowest bits of {@code raw}, as this type reads them. */
    BigInteger value(long raw) {
        int unused = Long.SIZE - Short.SIZE * registers;
        if (signed) {
            return BigInteger.valueOf(raw << unused >> unused);
        }
        BigInteger low = BigInteger.valueOf(raw & Long.MAX_VALUE);
        return raw < 0 ? low.setBit(Long.SIZE - 1) : low;
    }
}
