package com.monindo.protocol.modbus;

/**
 * A zero-based PDU address. Data model element number X has address X-1.
 *
 * @param value 0 to 65535
 */
public record Address(int value) {

    /**
     * Validates the value.
     *
     * @param value 0 to 65535
     */
    public Address {
        require(value);
    }

    /**
     * Validates an address.
     *
     * @param value the address
     * @return the address
     * @throws IllegalArgumentException if it is out of range
     */
    public static int require(int value) {
        if (value < 0 || value > 0xFFFF) {
            throw new IllegalArgumentException("address out of range 0-65535: " + value);
        }
        return value;
    }

    /**
     * Validates that a range of items ends inside the address space.
     *
     * @param start    the first address
     * @param quantity the number of items
     * @throws IllegalArgumentException if the range is out of range
     */
    public static void requireRange(int start, int quantity) {
        require(start);
        if (quantity < 0 || (long) start + quantity > 0x10000) {
            throw new IllegalArgumentException("range past address 65535: " + start + " + " + quantity);
        }
    }
}
