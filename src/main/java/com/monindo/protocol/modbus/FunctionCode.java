package com.monindo.protocol.modbus;

import java.util.List;
import java.util.Optional;

/**
 * The function code of a request: what the request asks the server to do. The constants are the public function
 * codes of the application protocol specification; the section of each constant is a section of that document.
 *
 * <p>A code that the specification does not define is still a valid value: it keeps its number, and
 * {@link #definition()} is empty. Two codes are equal if they have the same number, so compare a code with
 * {@link #equals(Object)}, not with {@code ==}.
 *
 * <p>Codes 128 to 255 do not exist as values. On the wire, an exception response sets the high bit of the function
 * code; the library takes this bit away and gives the code of the request.
 *
 * @param value 1 to 127
 * @spec https://www.modbus.org/file/secure/modbusprotocolspecification.pdf
 *       MODBUS Application Protocol Specification V1.1b3
 */
public record FunctionCode(int value) {

    /** Read Coils (01), section 6.1. */
    public static final FunctionCode READ_COILS = new FunctionCode(1);
    /** Read Discrete Inputs (02), section 6.2. */
    public static final FunctionCode READ_DISCRETE_INPUTS = new FunctionCode(2);
    /** Read Holding Registers (03), section 6.3. */
    public static final FunctionCode READ_HOLDING_REGISTERS = new FunctionCode(3);
    /** Read Input Registers (04), section 6.4. */
    public static final FunctionCode READ_INPUT_REGISTERS = new FunctionCode(4);
    /** Write Single Coil (05), section 6.5. */
    public static final FunctionCode WRITE_SINGLE_COIL = new FunctionCode(5);
    /** Write Single Register (06), section 6.6. */
    public static final FunctionCode WRITE_SINGLE_REGISTER = new FunctionCode(6);
    /** Read Exception Status (07), section 6.7. Serial line only. */
    public static final FunctionCode READ_EXCEPTION_STATUS = new FunctionCode(7);
    /** Diagnostics (08), section 6.8. Serial line only. */
    public static final FunctionCode DIAGNOSTICS = new FunctionCode(8);
    /** Get Comm Event Counter (11), section 6.9. Serial line only. */
    public static final FunctionCode GET_COMM_EVENT_COUNTER = new FunctionCode(11);
    /** Get Comm Event Log (12), section 6.10. Serial line only. */
    public static final FunctionCode GET_COMM_EVENT_LOG = new FunctionCode(12);
    /** Write Multiple Coils (15), section 6.11. */
    public static final FunctionCode WRITE_MULTIPLE_COILS = new FunctionCode(15);
    /** Write Multiple Registers (16), section 6.12. */
    public static final FunctionCode WRITE_MULTIPLE_REGISTERS = new FunctionCode(16);
    /** Report Server ID (17), section 6.13. Serial line only. */
    public static final FunctionCode REPORT_SERVER_ID = new FunctionCode(17);
    /** Read File Record (20), section 6.14. */
    public static final FunctionCode READ_FILE_RECORD = new FunctionCode(20);
    /** Write File Record (21), section 6.15. */
    public static final FunctionCode WRITE_FILE_RECORD = new FunctionCode(21);
    /** Mask Write Register (22), section 6.16. */
    public static final FunctionCode MASK_WRITE_REGISTER = new FunctionCode(22);
    /** Read/Write Multiple Registers (23), section 6.17. */
    public static final FunctionCode READ_WRITE_MULTIPLE_REGISTERS = new FunctionCode(23);
    /** Read FIFO Queue (24), section 6.18. */
    public static final FunctionCode READ_FIFO_QUEUE = new FunctionCode(24);
    /** Encapsulated Interface Transport (43), section 6.19. Read Device Identification is its MEI type 14. */
    public static final FunctionCode ENCAPSULATED_INTERFACE = new FunctionCode(43);

    /**
     * A function code that the specification defines, with its name.
     *
     * @param code       the function code
     * @param name       the name in one word, for example {@code ReadHoldingRegisters}
     * @param serialOnly {@code true} if the specification defines it for serial lines only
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
     * Creates a function code.
     *
     * @param value 1 to 127
     * @throws IllegalArgumentException if the value is out of range
     */
    public FunctionCode {
        if (value < 1 || value > 127) {
            throw new IllegalArgumentException("function code out of range 1-127: " + value);
        }
    }

    /**
     * Lists the function codes that the specification defines.
     *
     * @return an unmodifiable list of the definitions, by increasing code
     */
    public static List<Definition> defined() {
        return DEFINED;
    }

    /**
     * Gives the definition of this code.
     *
     * @return the definition, or empty for a code that the specification does not define
     */
    public Optional<Definition> definition() {
        return DEFINED.stream().filter(d -> d.code().value() == value).findFirst();
    }

    /**
     * Tells if the code is in a range that the specification leaves to users. A device can give these codes its own
     * meaning.
     *
     * @return {@code true} for 65 to 72 and 100 to 110
     */
    public boolean isUserDefined() {
        return value >= 65 && value <= 72 || value >= 100 && value <= 110;
    }
}
