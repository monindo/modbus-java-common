package com.monindo.protocol.modbus;

/**
 * Where the bytes of a value are in its registers. The letters A to D name the bytes of a 32-bit value: A is the most
 * significant byte. The name of an order gives the bytes in address order. The specification does not define values
 * wider than one register, so devices differ, and there is no default: read the manual of the device.
 *
 * <p>Each order has two parts: the order of the registers, and the order of the two bytes in each register. This
 * table shows the registers that hold the 32-bit value {@code 0x12345678} in each order:
 *
 * <table class="striped">
 *   <caption>The value 0x12345678 in two registers</caption>
 *   <thead>
 *     <tr><th scope="col">Order</th><th scope="col">First register</th><th scope="col">Second register</th>
 *         <th scope="col">Other names</th></tr>
 *   </thead>
 *   <tbody>
 *     <tr><th scope="row">{@link #ABCD}</th><td>{@code 0x1234}</td><td>{@code 0x5678}</td><td>big-endian</td></tr>
 *     <tr><th scope="row">{@link #CDAB}</th><td>{@code 0x5678}</td><td>{@code 0x1234}</td>
 *         <td>word swap, little-endian byte swap</td></tr>
 *     <tr><th scope="row">{@link #BADC}</th><td>{@code 0x3412}</td><td>{@code 0x7856}</td>
 *         <td>byte swap, big-endian byte swap</td></tr>
 *     <tr><th scope="row">{@link #DCBA}</th><td>{@code 0x7856}</td><td>{@code 0x3412}</td><td>little-endian</td></tr>
 *   </tbody>
 * </table>
 *
 * <p>For a 64-bit value, the same two parts apply: {@code ABCD} gives ABCDEFGH, {@code CDAB} gives GHEFCDAB,
 * {@code BADC} gives BADCFEHG and {@code DCBA} gives HGFEDCBA. For a 16-bit value and for text, only the byte part
 * applies.
 *
 * <p>If the manual does not give the order, read a value that you know, for example a float setpoint, with each order.
 * Only one order gives the expected value.
 */
public enum WordOrder {
    /** The most significant register first, bytes as the specification says: the order of the protocol itself. */
    ABCD(false, false),
    /** The least significant register first, bytes as the specification says. */
    CDAB(true, false),
    /** The most significant register first, the two bytes of each register swapped. */
    BADC(false, true),
    /** The least significant register first, the two bytes of each register swapped. */
    DCBA(true, true);

    private final boolean lowWordFirst;
    private final boolean bytesSwapped;

    WordOrder(boolean lowWordFirst, boolean bytesSwapped) {
        this.lowWordFirst = lowWordFirst;
        this.bytesSwapped = bytesSwapped;
    }

    boolean lowWordFirst() {
        return lowWordFirst;
    }

    boolean bytesSwapped() {
        return bytesSwapped;
    }
}
