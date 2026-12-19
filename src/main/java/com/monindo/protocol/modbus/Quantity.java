package com.monindo.protocol.modbus;

/**
 * A number of items. Each function has its own limits, for example 1 to 125 registers for a read of holding
 * registers. The client checks these limits before it sends a request.
 *
 * @param value 1 to 65535
 */
public record Quantity(int value) {

    /**
     * Creates a quantity.
     *
     * @param value 1 to 65535
     * @throws IllegalArgumentException if the value is out of range
     */
    public Quantity {
        require(value, 1, 0xFFFF);
    }

    /**
     * Checks a quantity against limits.
     *
     * @param value the quantity
     * @param min   the lowest permitted value
     * @param max   the highest permitted value
     * @return the same value, for use in an expression
     * @throws IllegalArgumentException if the value is less than {@code min} or more than {@code max}
     */
    public static int require(int value, int min, int max) {
        if (value < min || value > max) {
            throw new IllegalArgumentException("quantity out of range " + min + "-" + max + ": " + value);
        }
        return value;
    }
}
