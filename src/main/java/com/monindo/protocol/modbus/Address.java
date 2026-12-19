package com.monindo.protocol.modbus;

/**
 * A zero-based PDU address: the position of an item in one of the four tables of a device.
 *
 * <p>The protocol counts addresses from 0. Many device manuals count items from 1, and some add a digit for the
 * table. For example, a manual can call the first holding register "40001" or "register 1": its PDU address is 0. In
 * general, data model element number X has the PDU address X - 1. Section 4.4 of the application protocol
 * specification describes this model. Read the manual of the device to know which form it uses.
 *
 * <p>The client and the server take addresses as {@code int} values. The static methods of this record check them.
 *
 * @param value 0 to 65535
 * @spec https://www.modbus.org/file/secure/modbusprotocolspecification.pdf
 *       MODBUS Application Protocol Specification V1.1b3
 */
public record Address(int value) {

    /**
     * Creates an address.
     *
     * @param value 0 to 65535
     * @throws IllegalArgumentException if the value is out of range
     */
    public Address {
        require(value);
    }

    /**
     * Checks an address.
     *
     * @param value the address
     * @return the same value, for use in an expression
     * @throws IllegalArgumentException if the value is not 0 to 65535
     */
    public static int require(int value) {
        if (value < 0 || value > 0xFFFF) {
            throw new IllegalArgumentException("address out of range 0-65535: " + value);
        }
        return value;
    }

    /**
     * Checks that a range of items ends inside the address space. For example, the range of 10 items at address
     * 65530 is refused, because it ends after address 65535.
     *
     * @param start    the first address, 0 to 65535
     * @param quantity the number of items, 0 or more
     * @throws IllegalArgumentException if the start is out of range, if the quantity is negative, or if the range
     *                                  ends after address 65535
     */
    public static void requireRange(int start, int quantity) {
        require(start);
        if (quantity < 0 || (long) start + quantity > 0x10000) {
            throw new IllegalArgumentException("range past address 65535: " + start + " + " + quantity);
        }
    }
}
