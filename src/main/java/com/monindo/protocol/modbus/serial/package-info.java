/**
 * The serial line settings, and the interface between the Modbus libraries and a serial line.
 *
 * <p>The client and the server do the RTU or ASCII framing themselves. They read and write bytes through a
 * {@link SerialChannel}, which stands for one line. Three implementations exist:
 * <ul>
 *   <li>the serial port adapter, a separate module on jSerialComm, for a port of this computer;</li>
 *   <li>{@link SocketSerialChannel}, for a gateway that carries serial frames over TCP;</li>
 *   <li>{@link UdpSerialChannel}, for a gateway that carries serial frames in UDP datagrams.</li>
 * </ul>
 * An application can also implement {@link SerialChannel} for another kind of port.
 *
 * <p>{@link SerialSettings} holds the speed, the data bits, the parity and the stop bits, and gives the silences of
 * RTU framing:
 * {@snippet class=JavadocSnippetsTest region=serial-settings}
 *
 * @spec https://www.modbus.org/file/secure/modbusoverserial.pdf
 *       MODBUS over Serial Line Specification and Implementation Guide V1.02
 */
package com.monindo.protocol.modbus.serial;
