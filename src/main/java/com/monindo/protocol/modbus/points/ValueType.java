package com.monindo.protocol.modbus.points;

import com.monindo.protocol.modbus.IntegerType;
import java.util.Locale;
import java.util.Optional;

/** How the bits or registers of a point form its value. */
public enum ValueType {
    /**
     * On or off: a coil, a discrete input, one bit of a register ({@link Point#bit()}), or a whole register that is
     * off when it is 0.
     */
    BOOL(1, null),
    /** A signed 16-bit integer. */
    INT16(1, IntegerType.INT16),
    /** An unsigned 16-bit integer. */
    UINT16(1, IntegerType.UINT16),
    /** A signed 32-bit integer in 2 registers. */
    INT32(2, IntegerType.INT32),
    /** An unsigned 32-bit integer in 2 registers. */
    UINT32(2, IntegerType.UINT32),
    /** A signed 64-bit integer in 4 registers. */
    INT64(4, IntegerType.INT64),
    /** An unsigned 64-bit integer in 4 registers. */
    UINT64(4, IntegerType.UINT64),
    /** An IEEE 754 single-precision number in 2 registers. */
    FLOAT32(2, null),
    /** An IEEE 754 double-precision number in 4 registers. */
    FLOAT64(4, null),
    /** Text, two bytes in each register. The point gives the number of registers. */
    STRING(0, null);

    private final int registers;
    private final IntegerType integer;

    ValueType(int registers, IntegerType integer) {
        this.registers = registers;
        this.integer = integer;
    }

    /**
     * Gives the name of the type in a map file.
     *
     * @return the name in lower case, for example {@code float32}
     */
    public String label() {
        return name().toLowerCase(Locale.ROOT);
    }

    /**
     * Gives the number of registers or bits of a value.
     *
     * @return 1, 2 or 4; 0 for {@link #STRING}, whose length is in the point
     */
    public int registers() {
        return registers;
    }

    Optional<IntegerType> integer() {
        return Optional.ofNullable(integer);
    }
}
