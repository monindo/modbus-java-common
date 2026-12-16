package com.monindo.protocol.modbus.codec;

import com.monindo.protocol.modbus.Address;
import com.monindo.protocol.modbus.CoilValues;
import com.monindo.protocol.modbus.DataBytes;
import com.monindo.protocol.modbus.DeviceIdentification;
import com.monindo.protocol.modbus.ExceptionCode;
import com.monindo.protocol.modbus.FileRecord;
import com.monindo.protocol.modbus.FunctionCode;
import com.monindo.protocol.modbus.Quantity;
import com.monindo.protocol.modbus.RegisterValues;
import java.util.List;
import java.util.Objects;

/**
 * A response PDU. Each record validates its fields, so an instance can always be encoded into at most
 * {@value Limits#PDU_MAX} bytes. A response does not know its request: the client compares them.
 */
public sealed interface ModbusResponse {

    /**
     * Gives the function code of the request that this answers.
     *
     * @return the function code
     */
    FunctionCode functionCode();

    /**
     * Read Coils (01). A decoded answer holds all bits of its bytes; the client keeps the requested number.
     *
     * @param values 1 to 2000 coils
     */
    record ReadCoils(CoilValues values) implements ModbusResponse {
        /** Validates the size. */
        public ReadCoils {
            Quantity.require(values.size(), 1, Limits.READ_BITS_MAX);
        }

        @Override
        public FunctionCode functionCode() {
            return FunctionCode.READ_COILS;
        }
    }

    /**
     * Read Discrete Inputs (02), like {@link ReadCoils}.
     *
     * @param values 1 to 2000 inputs
     */
    record ReadDiscreteInputs(CoilValues values) implements ModbusResponse {
        /** Validates the size. */
        public ReadDiscreteInputs {
            Quantity.require(values.size(), 1, Limits.READ_BITS_MAX);
        }

        @Override
        public FunctionCode functionCode() {
            return FunctionCode.READ_DISCRETE_INPUTS;
        }
    }

    /**
     * Read Holding Registers (03).
     *
     * @param values 1 to 125 registers
     */
    record ReadHoldingRegisters(RegisterValues values) implements ModbusResponse {
        /** Validates the size. */
        public ReadHoldingRegisters {
            Quantity.require(values.size(), 1, Limits.READ_REGISTERS_MAX);
        }

        @Override
        public FunctionCode functionCode() {
            return FunctionCode.READ_HOLDING_REGISTERS;
        }
    }

    /**
     * Read Input Registers (04).
     *
     * @param values 1 to 125 registers
     */
    record ReadInputRegisters(RegisterValues values) implements ModbusResponse {
        /** Validates the size. */
        public ReadInputRegisters {
            Quantity.require(values.size(), 1, Limits.READ_REGISTERS_MAX);
        }

        @Override
        public FunctionCode functionCode() {
            return FunctionCode.READ_INPUT_REGISTERS;
        }
    }

    /**
     * Write Single Coil (05).
     *
     * @param address the coil
     * @param on      the state
     */
    record WriteSingleCoil(int address, boolean on) implements ModbusResponse {
        /** Validates the address. */
        public WriteSingleCoil {
            Address.require(address);
        }

        @Override
        public FunctionCode functionCode() {
            return FunctionCode.WRITE_SINGLE_COIL;
        }
    }

    /**
     * Write Single Register (06).
     *
     * @param address the register
     * @param value   0 to 65535
     */
    record WriteSingleRegister(int address, int value) implements ModbusResponse {
        /** Validates the fields. */
        public WriteSingleRegister {
            Address.require(address);
            Checks.requireU16(value);
        }

        @Override
        public FunctionCode functionCode() {
            return FunctionCode.WRITE_SINGLE_REGISTER;
        }
    }

    /**
     * Read Exception Status (07).
     *
     * @param status 8 device-specific bits
     */
    record ReadExceptionStatus(int status) implements ModbusResponse {
        /** Validates the status. */
        public ReadExceptionStatus {
            if (status < 0 || status > 0xFF) {
                throw new IllegalArgumentException("status out of range 0-255: " + status);
            }
        }

        @Override
        public FunctionCode functionCode() {
            return FunctionCode.READ_EXCEPTION_STATUS;
        }
    }

    /**
     * Diagnostics (08).
     *
     * @param subFunction 0 to 65535
     * @param data        2 bytes; sub-function 00 accepts 0 to 250 bytes
     */
    record Diagnostics(int subFunction, DataBytes data) implements ModbusResponse {
        /** Validates the fields. */
        public Diagnostics {
            Checks.requireDiagnostics(subFunction, data);
        }

        @Override
        public FunctionCode functionCode() {
            return FunctionCode.DIAGNOSTICS;
        }
    }

    /**
     * Get Comm Event Counter (11).
     *
     * @param status     0, or 65535 while the device is busy
     * @param eventCount 0 to 65535
     */
    record GetCommEventCounter(int status, int eventCount) implements ModbusResponse {
        /** Validates the fields. */
        public GetCommEventCounter {
            Checks.requireStatus(status);
            Checks.requireU16(eventCount);
        }

        @Override
        public FunctionCode functionCode() {
            return FunctionCode.GET_COMM_EVENT_COUNTER;
        }
    }

    /**
     * Get Comm Event Log (12).
     *
     * @param status       0, or 65535 while the device is busy
     * @param eventCount   0 to 65535
     * @param messageCount 0 to 65535
     * @param events       0 to 64 event bytes, most recent first
     */
    record GetCommEventLog(int status, int eventCount, int messageCount, DataBytes events) implements ModbusResponse {
        /** Validates the fields. */
        public GetCommEventLog {
            Checks.requireStatus(status);
            Checks.requireU16(eventCount);
            Checks.requireU16(messageCount);
            if (events.length() > Limits.EVENT_LOG_MAX) {
                throw new IllegalArgumentException("more than 64 events: " + events.length());
            }
        }

        @Override
        public FunctionCode functionCode() {
            return FunctionCode.GET_COMM_EVENT_LOG;
        }
    }

    /**
     * Write Multiple Coils (15).
     *
     * @param address  the first coil
     * @param quantity 1 to 1968
     */
    record WriteMultipleCoils(int address, int quantity) implements ModbusResponse {
        /** Validates the range. */
        public WriteMultipleCoils {
            Quantity.require(quantity, 1, Limits.WRITE_BITS_MAX);
            Address.requireRange(address, quantity);
        }

        @Override
        public FunctionCode functionCode() {
            return FunctionCode.WRITE_MULTIPLE_COILS;
        }
    }

    /**
     * Write Multiple Registers (16).
     *
     * @param address  the first register
     * @param quantity 1 to 123
     */
    record WriteMultipleRegisters(int address, int quantity) implements ModbusResponse {
        /** Validates the range. */
        public WriteMultipleRegisters {
            Quantity.require(quantity, 1, Limits.WRITE_REGISTERS_MAX);
            Address.requireRange(address, quantity);
        }

        @Override
        public FunctionCode functionCode() {
            return FunctionCode.WRITE_MULTIPLE_REGISTERS;
        }
    }

    /**
     * Report Server ID (17). The layout inside is device-specific, run indicator included.
     *
     * @param data 0 to 251 bytes
     */
    record ReportServerId(DataBytes data) implements ModbusResponse {
        /** Validates the size. */
        public ReportServerId {
            if (data.length() > Limits.PDU_MAX - 2) {
                throw new IllegalArgumentException("server id data too long: " + data.length());
            }
        }

        @Override
        public FunctionCode functionCode() {
            return FunctionCode.REPORT_SERVER_ID;
        }
    }

    /**
     * Read File Record (20).
     *
     * @param records the content of each requested range, in request order
     */
    record ReadFileRecord(List<RegisterValues> records) implements ModbusResponse {
        /** Validates the sizes and copies the list. */
        public ReadFileRecord {
            records = List.copyOf(records);
            long bytes = 0;
            for (RegisterValues r : records) {
                Quantity.require(r.size(), 1, (Limits.PDU_MAX - 4) / 2);
                bytes += 2 + 2L * r.size();
            }
            if (records.isEmpty() || bytes > Limits.PDU_MAX - 2) {
                throw new IllegalArgumentException("file record answer length not permitted: " + bytes);
            }
        }

        @Override
        public FunctionCode functionCode() {
            return FunctionCode.READ_FILE_RECORD;
        }
    }

    /**
     * Write File Record (21): an echo of the request.
     *
     * @param groups the written ranges
     */
    record WriteFileRecord(List<FileRecord> groups) implements ModbusResponse {
        /** Validates the sizes and copies the list. */
        public WriteFileRecord {
            groups = List.copyOf(groups);
            Checks.requireWriteGroups(groups);
        }

        @Override
        public FunctionCode functionCode() {
            return FunctionCode.WRITE_FILE_RECORD;
        }
    }

    /**
     * Mask Write Register (22): an echo of the request.
     *
     * @param address the register
     * @param andMask 0 to 65535
     * @param orMask  0 to 65535
     */
    record MaskWriteRegister(int address, int andMask, int orMask) implements ModbusResponse {
        /** Validates the fields. */
        public MaskWriteRegister {
            Address.require(address);
            Checks.requireU16(andMask);
            Checks.requireU16(orMask);
        }

        @Override
        public FunctionCode functionCode() {
            return FunctionCode.MASK_WRITE_REGISTER;
        }
    }

    /**
     * Read/Write Multiple Registers (23).
     *
     * @param values 1 to 125 registers
     */
    record ReadWriteMultipleRegisters(RegisterValues values) implements ModbusResponse {
        /** Validates the size. */
        public ReadWriteMultipleRegisters {
            Quantity.require(values.size(), 1, Limits.READ_REGISTERS_MAX);
        }

        @Override
        public FunctionCode functionCode() {
            return FunctionCode.READ_WRITE_MULTIPLE_REGISTERS;
        }
    }

    /**
     * Read FIFO Queue (24).
     *
     * @param values 0 to 31 registers
     */
    record ReadFifoQueue(RegisterValues values) implements ModbusResponse {
        /** Validates the size. */
        public ReadFifoQueue {
            if (values.size() > Limits.FIFO_MAX) {
                throw new IllegalArgumentException("more than 31 queued registers: " + values.size());
            }
        }

        @Override
        public FunctionCode functionCode() {
            return FunctionCode.READ_FIFO_QUEUE;
        }
    }

    /**
     * Read Device Identification (43, MEI type 14).
     *
     * @param accessCode     the access code of the request
     * @param identification the objects
     */
    record ReadDeviceIdentification(int accessCode, DeviceIdentification identification) implements ModbusResponse {
        /** Validates the sizes. */
        public ReadDeviceIdentification {
            Quantity.require(accessCode, 1, 4);
            long bytes = 7;
            for (DeviceIdentification.DeviceObject o : identification.objects()) {
                bytes += 2 + o.value().length();
            }
            if (bytes > Limits.PDU_MAX) {
                throw new IllegalArgumentException("objects do not fit in one PDU: " + bytes + " bytes");
            }
        }

        @Override
        public FunctionCode functionCode() {
            return FunctionCode.ENCAPSULATED_INTERFACE;
        }
    }

    /**
     * Function 43 with another MEI type. The data stays raw.
     *
     * @param meiType 0 to 255, not 14
     * @param data    at most 251 bytes
     */
    record EncapsulatedInterface(int meiType, DataBytes data) implements ModbusResponse {
        /** Validates the fields. */
        public EncapsulatedInterface {
            Checks.requireEncapsulated(meiType, data);
        }

        @Override
        public FunctionCode functionCode() {
            return FunctionCode.ENCAPSULATED_INTERFACE;
        }
    }

    /**
     * A function code that this library does not decode.
     *
     * @param functionCode a code that the standard does not define
     * @param data         at most 252 bytes
     */
    record Raw(FunctionCode functionCode, DataBytes data) implements ModbusResponse {
        /** Validates the fields. */
        public Raw {
            Checks.requireRaw(functionCode, data);
        }
    }

    /**
     * An exception response.
     *
     * @param functionCode  the function code of the request
     * @param exceptionCode the exception code
     */
    record Failure(FunctionCode functionCode, ExceptionCode exceptionCode) implements ModbusResponse {
        /** Validates the fields. */
        public Failure {
            Objects.requireNonNull(functionCode, "functionCode");
            Objects.requireNonNull(exceptionCode, "exceptionCode");
        }
    }
}
