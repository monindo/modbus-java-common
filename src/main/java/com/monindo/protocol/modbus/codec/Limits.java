package com.monindo.protocol.modbus.codec;

/** The size and quantity limits of the protocol. They are fixed by the standard, not settings. */
public final class Limits {

    private Limits() {
    }

    /** Largest PDU. */
    public static final int PDU_MAX = 253;
    /** Size of the MBAP header, unit id included. */
    public static final int MBAP_HEADER = 7;
    /** Largest Modbus TCP unit. */
    public static final int TCP_ADU_MAX = 260;
    /** Largest RTU frame. */
    public static final int RTU_ADU_MAX = 256;
    /** Smallest RTU frame: address, function code and CRC. */
    public static final int RTU_ADU_MIN = 4;
    /** Largest ASCII frame, delimiters included. */
    public static final int ASCII_ADU_MAX = 513;
    /** Default TCP port. */
    public static final int TCP_PORT = 502;
    /** Default port of Modbus/TCP Security. */
    public static final int TLS_PORT = 802;
    /** Highest slave address on a serial line. */
    public static final int SERIAL_ADDRESS_MAX = 247;
    /** Coils or inputs in one read. */
    public static final int READ_BITS_MAX = 2000;
    /** Registers in one read. */
    public static final int READ_REGISTERS_MAX = 125;
    /** Coils in one write. */
    public static final int WRITE_BITS_MAX = 1968;
    /** Registers in one write. */
    public static final int WRITE_REGISTERS_MAX = 123;
    /** Registers that function 23 writes. */
    public static final int READ_WRITE_WRITE_MAX = 121;
    /** Registers in a FIFO queue answer. */
    public static final int FIFO_MAX = 31;
    /** Smallest byte count of a Read File Record request. */
    public static final int READ_FILE_BYTES_MIN = 7;
    /** Largest byte count of a Read File Record request. */
    public static final int READ_FILE_BYTES_MAX = 245;
    /** Smallest data length of a Write File Record request. */
    public static final int WRITE_FILE_BYTES_MIN = 9;
    /** Largest data length of a Write File Record request. */
    public static final int WRITE_FILE_BYTES_MAX = 251;
    /** Highest record number of a file. */
    public static final int FILE_RECORD_MAX = 9999;
    /** Events in a comm event log answer. */
    public static final int EVENT_LOG_MAX = 64;
}
