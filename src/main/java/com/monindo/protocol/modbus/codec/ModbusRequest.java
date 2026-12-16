package com.monindo.protocol.modbus.codec;

import com.monindo.protocol.modbus.Address;
import com.monindo.protocol.modbus.CoilValues;
import com.monindo.protocol.modbus.DataBytes;
import com.monindo.protocol.modbus.FileRecord;
import com.monindo.protocol.modbus.FileReference;
import com.monindo.protocol.modbus.FunctionCode;
import com.monindo.protocol.modbus.Quantity;
import com.monindo.protocol.modbus.RegisterValues;
import java.util.List;

/**
 * A request PDU. Each record validates its fields, so an instance can always be encoded into at most
 * {@value Limits#PDU_MAX} bytes.
 */
public sealed interface ModbusRequest {

    /**
     * Gives the function code.
     *
     * @return the function code
     */
    FunctionCode functionCode();

    /**
     * Read Coils (01).
     *
     * @param address  the first coil
     * @param quantity 1 to 2000
     */
    record ReadCoils(int address, int quantity) implements ModbusRequest {
        /** Validates the range. */
        public ReadCoils {
            Checks.requireRead(address, quantity, Limits.READ_BITS_MAX);
        }

        @Override
        public FunctionCode functionCode() {
            return FunctionCode.READ_COILS;
        }
    }

    /**
     * Read Discrete Inputs (02).
     *
     * @param address  the first input
     * @param quantity 1 to 2000
     */
    record ReadDiscreteInputs(int address, int quantity) implements ModbusRequest {
        /** Validates the range. */
        public ReadDiscreteInputs {
            Checks.requireRead(address, quantity, Limits.READ_BITS_MAX);
        }

        @Override
        public FunctionCode functionCode() {
            return FunctionCode.READ_DISCRETE_INPUTS;
        }
    }

    /**
     * Read Holding Registers (03).
     *
     * @param address  the first register
     * @param quantity 1 to 125
     */
    record ReadHoldingRegisters(int address, int quantity) implements ModbusRequest {
        /** Validates the range. */
        public ReadHoldingRegisters {
            Checks.requireRead(address, quantity, Limits.READ_REGISTERS_MAX);
        }

        @Override
        public FunctionCode functionCode() {
            return FunctionCode.READ_HOLDING_REGISTERS;
        }
    }

    /**
     * Read Input Registers (04).
     *
     * @param address  the first register
     * @param quantity 1 to 125
     */
    record ReadInputRegisters(int address, int quantity) implements ModbusRequest {
        /** Validates the range. */
        public ReadInputRegisters {
            Checks.requireRead(address, quantity, Limits.READ_REGISTERS_MAX);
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
     * @param on      the new state
     */
    record WriteSingleCoil(int address, boolean on) implements ModbusRequest {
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
    record WriteSingleRegister(int address, int value) implements ModbusRequest {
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

    /** Read Exception Status (07). */
    record ReadExceptionStatus() implements ModbusRequest {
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
    record Diagnostics(int subFunction, DataBytes data) implements ModbusRequest {
        /** Validates the fields. */
        public Diagnostics {
            Checks.requireDiagnostics(subFunction, data);
        }

        @Override
        public FunctionCode functionCode() {
            return FunctionCode.DIAGNOSTICS;
        }
    }

    /** Get Comm Event Counter (11). */
    record GetCommEventCounter() implements ModbusRequest {
        @Override
        public FunctionCode functionCode() {
            return FunctionCode.GET_COMM_EVENT_COUNTER;
        }
    }

    /** Get Comm Event Log (12). */
    record GetCommEventLog() implements ModbusRequest {
        @Override
        public FunctionCode functionCode() {
            return FunctionCode.GET_COMM_EVENT_LOG;
        }
    }

    /**
     * Write Multiple Coils (15).
     *
     * @param address the first coil
     * @param values  1 to 1968 coils
     */
    record WriteMultipleCoils(int address, CoilValues values) implements ModbusRequest {
        /** Validates the range. */
        public WriteMultipleCoils {
            Quantity.require(values.size(), 1, Limits.WRITE_BITS_MAX);
            Address.requireRange(address, values.size());
        }

        @Override
        public FunctionCode functionCode() {
            return FunctionCode.WRITE_MULTIPLE_COILS;
        }
    }

    /**
     * Write Multiple Registers (16).
     *
     * @param address the first register
     * @param values  1 to 123 registers
     */
    record WriteMultipleRegisters(int address, RegisterValues values) implements ModbusRequest {
        /** Validates the range. */
        public WriteMultipleRegisters {
            Quantity.require(values.size(), 1, Limits.WRITE_REGISTERS_MAX);
            Address.requireRange(address, values.size());
        }

        @Override
        public FunctionCode functionCode() {
            return FunctionCode.WRITE_MULTIPLE_REGISTERS;
        }
    }

    /** Report Server ID (17). */
    record ReportServerId() implements ModbusRequest {
        @Override
        public FunctionCode functionCode() {
            return FunctionCode.REPORT_SERVER_ID;
        }
    }

    /**
     * Read File Record (20).
     *
     * @param references 1 to 35 ranges, whose answer fits in one PDU
     */
    record ReadFileRecord(List<FileReference> references) implements ModbusRequest {
        /** Validates the sizes and copies the list. */
        public ReadFileRecord {
            references = List.copyOf(references);
            Quantity.require(references.size() * Checks.FILE_REFERENCE_BYTES, Limits.READ_FILE_BYTES_MIN,
                    Limits.READ_FILE_BYTES_MAX);
            long response = 2;
            for (FileReference r : references) {
                response += 2 + 2L * r.length();
            }
            if (response > Limits.PDU_MAX) {
                throw new IllegalArgumentException("the answer would not fit in one PDU: " + response + " bytes");
            }
        }

        @Override
        public FunctionCode functionCode() {
            return FunctionCode.READ_FILE_RECORD;
        }
    }

    /**
     * Write File Record (21).
     *
     * @param groups ranges with their content, 9 to 251 bytes on the wire
     */
    record WriteFileRecord(List<FileRecord> groups) implements ModbusRequest {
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
     * Mask Write Register (22).
     *
     * @param address the register
     * @param andMask 0 to 65535
     * @param orMask  0 to 65535
     */
    record MaskWriteRegister(int address, int andMask, int orMask) implements ModbusRequest {
        /** Validates the fields. */
        public MaskWriteRegister {
            Address.require(address);
            Checks.requireU16(andMask);
            Checks.requireU16(orMask);
        }

        /**
         * Gives the new content of the register.
         *
         * @param current the content before the write
         * @return the content after the write
         */
        public int apply(int current) {
            Checks.requireU16(current);
            return (current & andMask | orMask & ~andMask) & 0xFFFF;
        }

        @Override
        public FunctionCode functionCode() {
            return FunctionCode.MASK_WRITE_REGISTER;
        }
    }

    /**
     * Read/Write Multiple Registers (23). The server writes first.
     *
     * @param readAddress  the first register to read
     * @param readQuantity 1 to 125
     * @param writeAddress the first register to write
     * @param writeValues  1 to 121 registers
     */
    record ReadWriteMultipleRegisters(int readAddress, int readQuantity, int writeAddress,
            RegisterValues writeValues) implements ModbusRequest {
        /** Validates the ranges. */
        public ReadWriteMultipleRegisters {
            Checks.requireRead(readAddress, readQuantity, Limits.READ_REGISTERS_MAX);
            Quantity.require(writeValues.size(), 1, Limits.READ_WRITE_WRITE_MAX);
            Address.requireRange(writeAddress, writeValues.size());
        }

        @Override
        public FunctionCode functionCode() {
            return FunctionCode.READ_WRITE_MULTIPLE_REGISTERS;
        }
    }

    /**
     * Read FIFO Queue (24).
     *
     * @param address the FIFO pointer address
     */
    record ReadFifoQueue(int address) implements ModbusRequest {
        /** Validates the address. */
        public ReadFifoQueue {
            Address.require(address);
        }

        @Override
        public FunctionCode functionCode() {
            return FunctionCode.READ_FIFO_QUEUE;
        }
    }

    /**
     * Read Device Identification (43, MEI type 14).
     *
     * @param accessCode 1 basic, 2 regular, 3 extended, 4 one object
     * @param objectId   0 to 255
     */
    record ReadDeviceIdentification(int accessCode, int objectId) implements ModbusRequest {
        /** Validates the fields. */
        public ReadDeviceIdentification {
            Quantity.require(accessCode, 1, 4);
            if (objectId < 0 || objectId > 0xFF) {
                throw new IllegalArgumentException("object id out of range 0-255: " + objectId);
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
    record EncapsulatedInterface(int meiType, DataBytes data) implements ModbusRequest {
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
    record Raw(FunctionCode functionCode, DataBytes data) implements ModbusRequest {
        /** Validates the fields. */
        public Raw {
            Checks.requireRaw(functionCode, data);
        }
    }
}
