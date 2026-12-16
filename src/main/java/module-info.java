/**
 * Modbus common layer. The internal packages are exported only to the client and server modules. Those modules are
 * built after this one, so javac cannot see them here: the "module not found" lint on the qualified exports is
 * suppressed for that reason.
 */
@SuppressWarnings("module")
module com.monindo.protocol.modbus.common {
    exports com.monindo.protocol.modbus;
    exports com.monindo.protocol.modbus.serial;
    exports com.monindo.protocol.modbus.tls;

    exports com.monindo.protocol.modbus.codec to com.monindo.protocol.modbus.client, com.monindo.protocol.modbus.server;
    exports com.monindo.protocol.modbus.transport
            to com.monindo.protocol.modbus.client, com.monindo.protocol.modbus.server;
}
