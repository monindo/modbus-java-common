package com.monindo.protocol.modbus;

/**
 * A number of items. Each function has its own limits, which the request checks.
 *
 * @param value 1 to 65535
 */
public record Quantity(int value) {

    /**
     * Validates the value.
     *
     * @param value 1 to 65535
     */
    public Quantity {
        require(value, 1, 0xFFFF);
    }

    /**
     * Validates a quantity against limits.
     *
     * @param value the quantity
     * @param min   the lowest permitted value
     * @param max   the highest permitted value
     * @return the quantity
     * @throws IllegalArgumentException if it is out of range
     */
    public static int require(int value, int min, int max) {
        if (value < min || value > max) {
            throw new IllegalArgumentException("quantity out of range " + min + "-" + max + ": " + value);
        }
        return value;
    }
}
