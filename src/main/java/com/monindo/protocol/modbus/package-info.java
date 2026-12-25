/**
 * The values, failures and diagnostics that the Modbus client and server share.
 *
 * <h2>Values</h2>
 * <table class="striped">
 *   <caption>Value types</caption>
 *   <thead>
 *     <tr><th scope="col">Type</th><th scope="col">Holds</th></tr>
 *   </thead>
 *   <tbody>
 *     <tr><th scope="row">{@link UnitId}</th><td>the unit identifier of Modbus TCP, or the slave address of a serial
 *         line</td></tr>
 *     <tr><th scope="row">{@link Address}, {@link Quantity}</th><td>a zero-based PDU address, and a number of
 *         items</td></tr>
 *     <tr><th scope="row">{@link CoilValues}</th><td>coils or discrete inputs: one bit each</td></tr>
 *     <tr><th scope="row">{@link RegisterValues}</th><td>holding or input registers: 16 bits each, with getters
 *         and a builder for wider values, floats, decimals and text</td></tr>
 *     <tr><th scope="row">{@link WordOrder}, {@link IntegerType}</th><td>how a device puts a value in its
 *         registers</td></tr>
 *     <tr><th scope="row">{@link DataBytes}</th><td>raw bytes, for diagnostics and for device-specific
 *         functions</td></tr>
 *     <tr><th scope="row">{@link FunctionCode}, {@link ExceptionCode}</th><td>the codes of a request and of an
 *         exception response</td></tr>
 *     <tr><th scope="row">{@link FileReference}, {@link FileRecord}</th><td>ranges of file records, for functions
 *         20 and 21</td></tr>
 *     <tr><th scope="row">{@link DeviceIdentification}, {@link CommEventCounter}, {@link CommEventLog}</th>
 *         <td>the answers of functions 43/14, 11 and 12</td></tr>
 *   </tbody>
 * </table>
 *
 * <p>Each value is immutable and thread-safe. It checks its content when it is created: content out of range causes
 * an {@link IllegalArgumentException}, and a {@code null} argument causes a {@link NullPointerException}.
 *
 * <h2>Failures</h2>
 * Each failure of an exchange is a subclass of the unchecked {@link ModbusException}:
 * {@link ModbusExceptionResponse}, {@link ModbusTimeoutException}, {@link ModbusConnectionException},
 * {@link ModbusOverloadException}, {@link ModbusProtocolException} or {@link DecodeException}. The message of a
 * failure never holds a secret, and holds at most a short hexadecimal prefix of the bytes of the peer. The
 * description of {@link ModbusException} shows how to tell them apart. {@link ModbusException#delivery()} tells if the request can
 * have reached the device, and {@link ModbusTimeoutException#received()} what arrived in place of the answer.
 *
 * <h2>Diagnostics</h2>
 * A client or a server sends each {@link DiagnosticEvent} to a {@link DiagnosticListener}, and writes it to the
 * {@link System.Logger} named {@code com.monindo.protocol.modbus}. Its {@code statistics()} method gives the
 * {@link Statistics}: the counters of requests, answers and events, for all units and for each one.
 *
 * @spec https://www.modbus.org/file/secure/modbusprotocolspecification.pdf
 *       MODBUS Application Protocol Specification V1.1b3
 */
package com.monindo.protocol.modbus;
