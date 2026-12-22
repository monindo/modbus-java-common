/**
 * The values, failures, serial line interface and TLS settings that the Modbus client and the Modbus server share.
 *
 * <p>An application seldom adds this module alone. The modules {@code com.monindo.protocol.modbus.client} and
 * {@code com.monindo.protocol.modbus.server} require it transitively, so their users get these types with them.
 *
 * <h2>Packages</h2>
 * <ul>
 *   <li>{@link com.monindo.protocol.modbus}: addresses, unit identifiers, register and coil values, function and
 *       exception codes, failures, and diagnostic events and counters.</li>
 *   <li>{@link com.monindo.protocol.modbus.points}: named values of a device, built in code or read from a CSV map,
 *       and their decoding and encoding.</li>
 *   <li>{@link com.monindo.protocol.modbus.serial}: line settings, and the {@code SerialChannel} interface that a
 *       serial port or a serial gateway implements.</li>
 *   <li>{@link com.monindo.protocol.modbus.tls}: the TLS settings of Modbus/TCP Security.</li>
 * </ul>
 *
 * <h2>Read typed values from registers</h2>
 * A register holds 16 bits. A device puts a wider value, a float or a text in several registers, in an order that
 * its manual gives. {@link com.monindo.protocol.modbus.RegisterValues} reads these values, and its builder writes
 * them:
 * {@snippet id=read-typed-values :
 * // Four registers as a device sends them, low word first (CDAB).
 * RegisterValues registers = RegisterValues.of(0x0000, 0x41A4, 0x0929, 0x0000);
 *
 * float temperature = registers.getFloat(0, WordOrder.CDAB);                           // 20.5
 * BigDecimal energy = registers.getDecimal(2, IntegerType.UINT32, WordOrder.CDAB, 2);  // 23.45
 * }
 *
 * <h2>Rules for all types</h2>
 * <ul>
 *   <li>An address is a zero-based PDU address. The register that a device manual calls 40001 is often holding
 *       register address 0. See {@link com.monindo.protocol.modbus.Address}.</li>
 *   <li>Each value is immutable. It checks its content when it is created, and throws
 *       {@link java.lang.IllegalArgumentException} for content out of range.</li>
 *   <li>No method accepts {@code null} unless its documentation says so. A {@code null} argument causes a
 *       {@link java.lang.NullPointerException}.</li>
 *   <li>Each failure of a Modbus exchange is an unchecked
 *       {@link com.monindo.protocol.modbus.ModbusException}.</li>
 * </ul>
 *
 * @spec https://www.modbus.org/file/secure/modbusprotocolspecification.pdf
 *       MODBUS Application Protocol Specification V1.1b3
 * @spec https://www.modbus.org/file/secure/modbusoverserial.pdf
 *       MODBUS over Serial Line Specification and Implementation Guide V1.02
 * @spec https://www.modbus.org/file/secure/modbussecurityprotocol.pdf
 *       MODBUS/TCP Security Protocol Specification v36
 */
// The internal packages codec and transport are exported only to the client and server modules. Those modules are
// built after this one, so javac cannot see them here: the "module not found" lint on the qualified exports is
// suppressed for that reason.
@SuppressWarnings("module")
module com.monindo.protocol.modbus.common {
    exports com.monindo.protocol.modbus;
    exports com.monindo.protocol.modbus.points;
    exports com.monindo.protocol.modbus.serial;
    exports com.monindo.protocol.modbus.tls;

    exports com.monindo.protocol.modbus.codec to com.monindo.protocol.modbus.client, com.monindo.protocol.modbus.server;
    exports com.monindo.protocol.modbus.transport
            to com.monindo.protocol.modbus.client, com.monindo.protocol.modbus.server;
}
