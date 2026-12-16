package com.monindo.protocol.modbus;

import java.util.List;
import java.util.Optional;

/**
 * A function code of a request. An unknown code keeps its number.
 *
 * @param value 1 to 127; codes above 127 exist only on the wire, in exception responses
 */
public record FunctionCode(int value) {

    /** Read Coils. */
    public static final FunctionCode READ_COILS = new FunctionCode(1);
    /** Read Discrete Inputs. */
    public static final FunctionCode READ_DISCRETE_INPUTS = new FunctionCode(2);
    /** Read Holding Registers. */
    public static final FunctionCode READ_HOLDING_REGISTERS = new FunctionCode(3);
    /** Read Input Registers. */
    public static final FunctionCode READ_INPUT_REGISTERS = new FunctionCode(4);
    /** Write Single Coil. */
    public static final FunctionCode WRITE_SINGLE_COIL = new FunctionCode(5);
    /** Write Single Register. */
    public static final FunctionCode WRITE_SINGLE_REGISTER = new FunctionCode(6);
    /** Read Exception Status (serial line). */
    public static final FunctionCode READ_EXCEPTION_STATUS = new FunctionCode(7);
    /** Diagnostics (serial line). */
    public static final FunctionCode DIAGNOSTICS = new FunctionCode(8);
    /** Get Comm Event Counter (serial line). */
    public static final FunctionCode GET_COMM_EVENT_COUNTER = new FunctionCode(11);
    /** Get Comm Event Log (serial line). */
    public static final FunctionCode GET_COMM_EVENT_LOG = new FunctionCode(12);
    /** Write Multiple Coils. */
    public static final FunctionCode WRITE_MULTIPLE_COILS = new FunctionCode(15);
    /** Write Multiple Registers. */
    public static final FunctionCode WRITE_MULTIPLE_REGISTERS = new FunctionCode(16);
    /** Report Server ID (serial line). */
    public static final FunctionCode REPORT_SERVER_ID = new FunctionCode(17);
    /** Read File Record. */
    public static final FunctionCode READ_FILE_RECORD = new FunctionCode(20);
    /** Write File Record. */
    public static final FunctionCode WRITE_FILE_RECORD = new FunctionCode(21);
    /** Mask Write Register. */
    public static final FunctionCode MASK_WRITE_REGISTER = new FunctionCode(22);
    /** Read/Write Multiple Registers. */
    public static final FunctionCode READ_WRITE_MULTIPLE_REGISTERS = new FunctionCode(23);
    /** Read FIFO Queue. */
    public static final FunctionCode READ_FIFO_QUEUE = new FunctionCode(24);
    /** Encapsulated Interface Transport. */
    public static final FunctionCode ENCAPSULATED_INTERFACE = new FunctionCode(43);

    /**
     * A function code that the standard defines.
     *
     * @param code       the function code
     * @param name       the name
     * @param serialOnly {@code true} if the standard defines it for serial lines only
     */
    public record Definition(FunctionCode code, String name, boolean serialOnly) {
    }

    private static final List<Definition> DEFINED = List.of(
            new Definition(READ_COILS, "ReadCoils", false),
            new Definition(READ_DISCRETE_INPUTS, "ReadDiscreteInputs", false),
            new Definition(READ_HOLDING_REGISTERS, "ReadHoldingRegisters", false),
            new Definition(READ_INPUT_REGISTERS, "ReadInputRegisters", false),
            new Definition(WRITE_SINGLE_COIL, "WriteSingleCoil", false),
            new Definition(WRITE_SINGLE_REGISTER, "WriteSingleRegister", false),
            new Definition(READ_EXCEPTION_STATUS, "ReadExceptionStatus", true),
            new Definition(DIAGNOSTICS, "Diagnostics", true),
            new Definition(GET_COMM_EVENT_COUNTER, "GetCommEventCounter", true),
            new Definition(GET_COMM_EVENT_LOG, "GetCommEventLog", true),
            new Definition(WRITE_MULTIPLE_COILS, "WriteMultipleCoils", false),
            new Definition(WRITE_MULTIPLE_REGISTERS, "WriteMultipleRegisters", false),
            new Definition(REPORT_SERVER_ID, "ReportServerId", true),
            new Definition(READ_FILE_RECORD, "ReadFileRecord", false),
            new Definition(WRITE_FILE_RECORD, "WriteFileRecord", false),
            new Definition(MASK_WRITE_REGISTER, "MaskWriteRegister", false),
            new Definition(READ_WRITE_MULTIPLE_REGISTERS, "ReadWriteMultipleRegisters", false),
            new Definition(READ_FIFO_QUEUE, "ReadFifoQueue", false),
            new Definition(ENCAPSULATED_INTERFACE, "EncapsulatedInterfaceTransport", false));

    /**
     * Validates the value.
     *
     * @param value 1 to 127
     */
    public FunctionCode {
        if (value < 1 || value > 127) {
            throw new IllegalArgumentException("function code out of range 1-127: " + value);
        }
    }

    /**
     * Lists the function codes that the standard defines.
     *
     * @return the definitions, by increasing code
     */
    public static List<Definition> defined() {
        return DEFINED;
    }

    /**
     * Gives the definition of this code.
     *
     * @return the definition, or empty for another code
     */
    public Optional<Definition> definition() {
        return DEFINED.stream().filter(d -> d.code().value() == value).findFirst();
    }

    /**
     * Tells if the code is in a range that the standard leaves to users.
     *
     * @return {@code true} for 65 to 72 and 100 to 110
     */
    public boolean isUserDefined() {
        return value >= 65 && value <= 72 || value >= 100 && value <= 110;
    }
}
