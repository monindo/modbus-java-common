package com.monindo.protocol.modbus.codec;

import java.util.HashMap;
import java.util.Map;

/** The sub-functions of function 08 that the standard defines. */
public final class DiagnosticsSubFunction {

    private DiagnosticsSubFunction() {
    }

    /** Return the request data. */
    public static final int RETURN_QUERY_DATA = 0x00;
    /** Restart the serial port. */
    public static final int RESTART_COMMUNICATIONS = 0x01;
    /** Return the diagnostic register. */
    public static final int RETURN_DIAGNOSTIC_REGISTER = 0x02;
    /** Change the ASCII end delimiter. */
    public static final int CHANGE_ASCII_DELIMITER = 0x03;
    /** Force listen-only mode. */
    public static final int FORCE_LISTEN_ONLY = 0x04;
    /** Clear the counters and the diagnostic register. */
    public static final int CLEAR_COUNTERS = 0x0A;
    /** First counter query. */
    public static final int BUS_MESSAGE_COUNT = 0x0B;
    /** Bus communication errors. */
    public static final int BUS_COMMUNICATION_ERROR_COUNT = 0x0C;
    /** Exception responses. */
    public static final int BUS_EXCEPTION_ERROR_COUNT = 0x0D;
    /** Messages for this server. */
    public static final int SERVER_MESSAGE_COUNT = 0x0E;
    /** Messages without a response. */
    public static final int SERVER_NO_RESPONSE_COUNT = 0x0F;
    /** Negative acknowledges. */
    public static final int SERVER_NAK_COUNT = 0x10;
    /** Busy answers. */
    public static final int SERVER_BUSY_COUNT = 0x11;
    /** Character overruns. */
    public static final int BUS_CHARACTER_OVERRUN_COUNT = 0x12;
    /** Clear the overrun counter. */
    public static final int CLEAR_OVERRUN_COUNTER = 0x14;

    private static final Map<Integer, String> NAMES = Map.ofEntries(
            Map.entry(RETURN_QUERY_DATA, "ReturnQueryData"),
            Map.entry(RESTART_COMMUNICATIONS, "RestartCommunicationsOption"),
            Map.entry(RETURN_DIAGNOSTIC_REGISTER, "ReturnDiagnosticRegister"),
            Map.entry(CHANGE_ASCII_DELIMITER, "ChangeAsciiInputDelimiter"),
            Map.entry(FORCE_LISTEN_ONLY, "ForceListenOnlyMode"),
            Map.entry(CLEAR_COUNTERS, "ClearCountersAndDiagnosticRegister"),
            Map.entry(BUS_MESSAGE_COUNT, "ReturnBusMessageCount"),
            Map.entry(BUS_COMMUNICATION_ERROR_COUNT, "ReturnBusCommunicationErrorCount"),
            Map.entry(BUS_EXCEPTION_ERROR_COUNT, "ReturnBusExceptionErrorCount"),
            Map.entry(SERVER_MESSAGE_COUNT, "ReturnServerMessageCount"),
            Map.entry(SERVER_NO_RESPONSE_COUNT, "ReturnServerNoResponseCount"),
            Map.entry(SERVER_NAK_COUNT, "ReturnServerNakCount"),
            Map.entry(SERVER_BUSY_COUNT, "ReturnServerBusyCount"),
            Map.entry(BUS_CHARACTER_OVERRUN_COUNT, "ReturnBusCharacterOverrunCount"),
            Map.entry(CLEAR_OVERRUN_COUNTER, "ClearOverrunCounterAndFlag"));

    /**
     * Gives the defined sub-functions with their names.
     *
     * @return the names by sub-function code
     */
    public static Map<Integer, String> names() {
        return new HashMap<>(NAMES);
    }
}
