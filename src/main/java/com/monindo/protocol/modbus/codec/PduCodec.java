package com.monindo.protocol.modbus.codec;

import com.monindo.protocol.modbus.CoilValues;
import com.monindo.protocol.modbus.DataBytes;
import com.monindo.protocol.modbus.DecodeException;
import com.monindo.protocol.modbus.DecodeException.Reason;
import com.monindo.protocol.modbus.DeviceIdentification;
import com.monindo.protocol.modbus.ExceptionCode;
import com.monindo.protocol.modbus.FileRecord;
import com.monindo.protocol.modbus.FileReference;
import com.monindo.protocol.modbus.FunctionCode;
import com.monindo.protocol.modbus.RegisterValues;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * Encodes and decodes PDUs: a function code and its data.
 *
 * <p>A decoded request is checked in the order of the standard: function code, then values (exception 03), then
 * address range (exception 02). The {@link DecodeException} tells which exception code a server answers.
 */
public final class PduCodec {

    /** The MEI type of Read Device Identification. */
    public static final int MEI_DEVICE_IDENTIFICATION = 14;

    private static final int EXCEPTION_FLAG = 0x80;
    private static final int COIL_ON = 0xFF00;

    private PduCodec() {
    }

    /**
     * Encodes a request.
     *
     * @param request the request
     * @return the PDU
     */
    public static byte[] encode(ModbusRequest request) {
        ByteBuffer out = start(request.functionCode().value());
        switch (request) {
            case ModbusRequest.ReadCoils r -> u16(out, r.address(), r.quantity());
            case ModbusRequest.ReadDiscreteInputs r -> u16(out, r.address(), r.quantity());
            case ModbusRequest.ReadHoldingRegisters r -> u16(out, r.address(), r.quantity());
            case ModbusRequest.ReadInputRegisters r -> u16(out, r.address(), r.quantity());
            case ModbusRequest.WriteSingleCoil r -> u16(out, r.address(), r.on() ? COIL_ON : 0);
            case ModbusRequest.WriteSingleRegister r -> u16(out, r.address(), r.value());
            case ModbusRequest.ReadExceptionStatus r -> { }
            case ModbusRequest.Diagnostics r -> {
                u16(out, r.subFunction());
                out.put(r.data().toByteArray());
            }
            case ModbusRequest.GetCommEventCounter r -> { }
            case ModbusRequest.GetCommEventLog r -> { }
            case ModbusRequest.WriteMultipleCoils r -> {
                u16(out, r.address(), r.values().size());
                bits(out, r.values());
            }
            case ModbusRequest.WriteMultipleRegisters r -> {
                u16(out, r.address(), r.values().size());
                out.put((byte) (2 * r.values().size()));
                registers(out, r.values());
            }
            case ModbusRequest.ReportServerId r -> { }
            case ModbusRequest.ReadFileRecord r -> {
                out.put((byte) (r.references().size() * Checks.FILE_REFERENCE_BYTES));
                for (FileReference ref : r.references()) {
                    out.put((byte) Checks.FILE_REFERENCE_TYPE);
                    u16(out, ref.file(), ref.record(), ref.length());
                }
            }
            case ModbusRequest.WriteFileRecord r -> groups(out, r.groups());
            case ModbusRequest.MaskWriteRegister r -> u16(out, r.address(), r.andMask(), r.orMask());
            case ModbusRequest.ReadWriteMultipleRegisters r -> {
                u16(out, r.readAddress(), r.readQuantity(), r.writeAddress(), r.writeValues().size());
                out.put((byte) (2 * r.writeValues().size()));
                registers(out, r.writeValues());
            }
            case ModbusRequest.ReadFifoQueue r -> u16(out, r.address());
            case ModbusRequest.ReadDeviceIdentification r ->
                    out.put((byte) MEI_DEVICE_IDENTIFICATION).put((byte) r.accessCode()).put((byte) r.objectId());
            case ModbusRequest.EncapsulatedInterface r ->
                    out.put((byte) r.meiType()).put(r.data().toByteArray());
            case ModbusRequest.Raw r -> out.put(r.data().toByteArray());
        }
        return finish(out);
    }

    /**
     * Encodes a response.
     *
     * @param response the response
     * @return the PDU
     */
    public static byte[] encode(ModbusResponse response) {
        boolean failure = response instanceof ModbusResponse.Failure;
        ByteBuffer out = start(response.functionCode().value() | (failure ? EXCEPTION_FLAG : 0));
        switch (response) {
            case ModbusResponse.ReadCoils r -> bits(out, r.values());
            case ModbusResponse.ReadDiscreteInputs r -> bits(out, r.values());
            case ModbusResponse.ReadHoldingRegisters r -> countedRegisters(out, r.values());
            case ModbusResponse.ReadInputRegisters r -> countedRegisters(out, r.values());
            case ModbusResponse.WriteSingleCoil r -> u16(out, r.address(), r.on() ? COIL_ON : 0);
            case ModbusResponse.WriteSingleRegister r -> u16(out, r.address(), r.value());
            case ModbusResponse.ReadExceptionStatus r -> out.put((byte) r.status());
            case ModbusResponse.Diagnostics r -> {
                u16(out, r.subFunction());
                out.put(r.data().toByteArray());
            }
            case ModbusResponse.GetCommEventCounter r -> u16(out, r.status(), r.eventCount());
            case ModbusResponse.GetCommEventLog r -> {
                out.put((byte) (6 + r.events().length()));
                u16(out, r.status(), r.eventCount(), r.messageCount());
                out.put(r.events().toByteArray());
            }
            case ModbusResponse.WriteMultipleCoils r -> u16(out, r.address(), r.quantity());
            case ModbusResponse.WriteMultipleRegisters r -> u16(out, r.address(), r.quantity());
            case ModbusResponse.ReportServerId r ->
                    out.put((byte) r.data().length()).put(r.data().toByteArray());
            case ModbusResponse.ReadFileRecord r -> {
                int length = r.records().stream().mapToInt(v -> 2 + 2 * v.size()).sum();
                out.put((byte) length);
                for (RegisterValues values : r.records()) {
                    out.put((byte) (1 + 2 * values.size())).put((byte) Checks.FILE_REFERENCE_TYPE);
                    registers(out, values);
                }
            }
            case ModbusResponse.WriteFileRecord r -> groups(out, r.groups());
            case ModbusResponse.MaskWriteRegister r -> u16(out, r.address(), r.andMask(), r.orMask());
            case ModbusResponse.ReadWriteMultipleRegisters r -> countedRegisters(out, r.values());
            case ModbusResponse.ReadFifoQueue r -> {
                u16(out, 2 + 2 * r.values().size(), r.values().size());
                registers(out, r.values());
            }
            case ModbusResponse.ReadDeviceIdentification r -> {
                DeviceIdentification id = r.identification();
                out.put((byte) MEI_DEVICE_IDENTIFICATION).put((byte) r.accessCode())
                        .put((byte) id.conformityLevel()).put((byte) (id.moreFollows() ? 0xFF : 0))
                        .put((byte) id.nextObjectId()).put((byte) id.objects().size());
                for (DeviceIdentification.DeviceObject o : id.objects()) {
                    out.put((byte) o.id()).put((byte) o.value().length()).put(o.value().toByteArray());
                }
            }
            case ModbusResponse.EncapsulatedInterface r ->
                    out.put((byte) r.meiType()).put(r.data().toByteArray());
            case ModbusResponse.Raw r -> out.put(r.data().toByteArray());
            case ModbusResponse.Failure r -> out.put((byte) r.exceptionCode().value());
        }
        return finish(out);
    }

    /**
     * Decodes a request. A function code that the standard does not define gives a {@link ModbusRequest.Raw}.
     *
     * @param pdu the PDU
     * @return the request
     * @throws DecodeException if the bytes are not a valid request
     */
    public static ModbusRequest decodeRequest(byte[] pdu) {
        ByteView in = open(pdu);
        int function = in.u8();
        if (function == 0 || function >= EXCEPTION_FLAG) {
            throw DecodeException.forRequest(Reason.UNEXPECTED_FUNCTION, 1, "function code not permitted", pdu);
        }
        try {
            ModbusRequest request = request(function, in, pdu);
            in.end();
            return request;
        } catch (IllegalArgumentException e) {
            throw DecodeException.forRequest(Reason.ILLEGAL_VALUE, 3, "a field is out of range", pdu);
        }
    }

    /**
     * Decodes the response to a request.
     *
     * @param pdu      the PDU
     * @param expected the function code of the request
     * @return the response, which is a {@link ModbusResponse.Failure} for an exception response
     * @throws DecodeException if the bytes are not a valid response to that function
     */
    public static ModbusResponse decodeResponse(byte[] pdu, FunctionCode expected) {
        Objects.requireNonNull(expected, "expected");
        ByteView in = open(pdu);
        int function = in.u8();
        try {
            if (function == (expected.value() | EXCEPTION_FLAG)) {
                ModbusResponse failure = new ModbusResponse.Failure(expected, new ExceptionCode(in.u8()));
                in.end();
                return failure;
            }
            if (function != expected.value()) {
                throw DecodeException.of(Reason.UNEXPECTED_FUNCTION, "not the requested function code", pdu);
            }
            ModbusResponse response = response(function, in, pdu);
            in.end();
            return response;
        } catch (IllegalArgumentException e) {
            throw DecodeException.of(Reason.ILLEGAL_VALUE, "a field is out of range", pdu);
        }
    }

    private static ModbusRequest request(int function, ByteView in, byte[] pdu) {
        return switch (function) {
            case 1 -> {
                int[] r = readRange(in, Limits.READ_BITS_MAX, pdu);
                yield new ModbusRequest.ReadCoils(r[0], r[1]);
            }
            case 2 -> {
                int[] r = readRange(in, Limits.READ_BITS_MAX, pdu);
                yield new ModbusRequest.ReadDiscreteInputs(r[0], r[1]);
            }
            case 3 -> {
                int[] r = readRange(in, Limits.READ_REGISTERS_MAX, pdu);
                yield new ModbusRequest.ReadHoldingRegisters(r[0], r[1]);
            }
            case 4 -> {
                int[] r = readRange(in, Limits.READ_REGISTERS_MAX, pdu);
                yield new ModbusRequest.ReadInputRegisters(r[0], r[1]);
            }
            case 5 -> new ModbusRequest.WriteSingleCoil(in.u16(), coil(in.u16(), pdu));
            case 6 -> new ModbusRequest.WriteSingleRegister(in.u16(), in.u16());
            case 7 -> new ModbusRequest.ReadExceptionStatus();
            case 8 -> new ModbusRequest.Diagnostics(in.u16(), in.bytes(in.remaining()));
            case 11 -> new ModbusRequest.GetCommEventCounter();
            case 12 -> new ModbusRequest.GetCommEventLog();
            case 15 -> writeCoils(in, pdu);
            case 16 -> writeRegisters(in, pdu);
            case 17 -> new ModbusRequest.ReportServerId();
            case 20 -> readFile(in, pdu);
            case 21 -> new ModbusRequest.WriteFileRecord(fileGroups(in, pdu));
            case 22 -> new ModbusRequest.MaskWriteRegister(in.u16(), in.u16(), in.u16());
            case 23 -> readWrite(in, pdu);
            case 24 -> new ModbusRequest.ReadFifoQueue(in.u16());
            case 43 -> {
                int meiType = in.u8();
                yield meiType == MEI_DEVICE_IDENTIFICATION
                        ? new ModbusRequest.ReadDeviceIdentification(in.u8(), in.u8())
                        : new ModbusRequest.EncapsulatedInterface(meiType, in.bytes(in.remaining()));
            }
            default -> new ModbusRequest.Raw(new FunctionCode(function), in.bytes(in.remaining()));
        };
    }

    private static int[] readRange(ByteView in, int max, byte[] pdu) {
        int address = in.u16();
        int quantity = in.u16();
        in.end();
        value(quantity >= 1 && quantity <= max, "quantity", pdu);
        address(address, quantity, pdu);
        return new int[] {address, quantity};
    }

    private static ModbusRequest writeCoils(ByteView in, byte[] pdu) {
        int address = in.u16();
        int quantity = in.u16();
        int byteCount = in.u8();
        value(quantity >= 1 && quantity <= Limits.WRITE_BITS_MAX, "quantity", pdu);
        value(byteCount == (quantity + 7) / 8 && byteCount == in.remaining(), "byte count", pdu);
        address(address, quantity, pdu);
        return new ModbusRequest.WriteMultipleCoils(address, CoilValues.of(in.bits(byteCount, quantity)));
    }

    private static ModbusRequest writeRegisters(ByteView in, byte[] pdu) {
        int address = in.u16();
        int quantity = in.u16();
        int byteCount = in.u8();
        value(quantity >= 1 && quantity <= Limits.WRITE_REGISTERS_MAX, "quantity", pdu);
        value(byteCount == 2 * quantity && byteCount == in.remaining(), "byte count", pdu);
        address(address, quantity, pdu);
        return new ModbusRequest.WriteMultipleRegisters(address, RegisterValues.of(in.registers(quantity)));
    }

    private static ModbusRequest readWrite(ByteView in, byte[] pdu) {
        int readAddress = in.u16();
        int readQuantity = in.u16();
        int writeAddress = in.u16();
        int writeQuantity = in.u16();
        int byteCount = in.u8();
        value(readQuantity >= 1 && readQuantity <= Limits.READ_REGISTERS_MAX, "read quantity", pdu);
        value(writeQuantity >= 1 && writeQuantity <= Limits.READ_WRITE_WRITE_MAX, "write quantity", pdu);
        value(byteCount == 2 * writeQuantity && byteCount == in.remaining(), "byte count", pdu);
        address(readAddress, readQuantity, pdu);
        address(writeAddress, writeQuantity, pdu);
        return new ModbusRequest.ReadWriteMultipleRegisters(readAddress, readQuantity, writeAddress,
                RegisterValues.of(in.registers(writeQuantity)));
    }

    private static ModbusRequest readFile(ByteView in, byte[] pdu) {
        int byteCount = in.u8();
        value(byteCount >= Limits.READ_FILE_BYTES_MIN && byteCount <= Limits.READ_FILE_BYTES_MAX
                && byteCount % Checks.FILE_REFERENCE_BYTES == 0 && byteCount == in.remaining(), "byte count", pdu);
        List<FileReference> references = new ArrayList<>();
        while (in.remaining() > 0) {
            int type = in.u8();
            int file = in.u16();
            int record = in.u16();
            int length = in.u16();
            fileAddress(type, file, record, length, pdu);
            references.add(new FileReference(file, record, length));
        }
        return new ModbusRequest.ReadFileRecord(references);
    }

    /** The groups of function 21, request and response. */
    private static List<FileRecord> fileGroups(ByteView in, byte[] pdu) {
        int byteCount = in.u8();
        value(byteCount >= Limits.WRITE_FILE_BYTES_MIN && byteCount <= Limits.WRITE_FILE_BYTES_MAX
                && byteCount == in.remaining(), "data length", pdu);
        List<FileRecord> groups = new ArrayList<>();
        while (in.remaining() > 0) {
            int type = in.u8();
            int file = in.u16();
            int record = in.u16();
            int length = in.u16();
            fileAddress(type, file, record, length, pdu);
            groups.add(new FileRecord(file, record, RegisterValues.of(in.registers(length))));
        }
        return groups;
    }

    private static void fileAddress(int type, int file, int record, int length, byte[] pdu) {
        value(length >= 1, "record length", pdu);
        if (type != Checks.FILE_REFERENCE_TYPE || file == 0 || record + length > Limits.FILE_RECORD_MAX + 1) {
            throw DecodeException.forRequest(Reason.ILLEGAL_ADDRESS, 2, "file reference not permitted", pdu);
        }
    }

    private static ModbusResponse response(int function, ByteView in, byte[] pdu) {
        return switch (function) {
            case 1 -> new ModbusResponse.ReadCoils(countedBits(in, pdu));
            case 2 -> new ModbusResponse.ReadDiscreteInputs(countedBits(in, pdu));
            case 3 -> new ModbusResponse.ReadHoldingRegisters(countedRegisters(in, pdu));
            case 4 -> new ModbusResponse.ReadInputRegisters(countedRegisters(in, pdu));
            case 5 -> new ModbusResponse.WriteSingleCoil(in.u16(), coil(in.u16(), pdu));
            case 6 -> new ModbusResponse.WriteSingleRegister(in.u16(), in.u16());
            case 7 -> new ModbusResponse.ReadExceptionStatus(in.u8());
            case 8 -> new ModbusResponse.Diagnostics(in.u16(), in.bytes(in.remaining()));
            case 11 -> new ModbusResponse.GetCommEventCounter(in.u16(), in.u16());
            case 12 -> {
                int byteCount = in.u8();
                length(byteCount >= 6 && byteCount == in.remaining(), pdu);
                yield new ModbusResponse.GetCommEventLog(in.u16(), in.u16(), in.u16(), in.bytes(byteCount - 6));
            }
            case 15 -> new ModbusResponse.WriteMultipleCoils(in.u16(), in.u16());
            case 16 -> new ModbusResponse.WriteMultipleRegisters(in.u16(), in.u16());
            case 17 -> new ModbusResponse.ReportServerId(in.bytes(in.u8()));
            case 20 -> fileContent(in, pdu);
            case 21 -> new ModbusResponse.WriteFileRecord(fileGroups(in, pdu));
            case 22 -> new ModbusResponse.MaskWriteRegister(in.u16(), in.u16(), in.u16());
            case 23 -> new ModbusResponse.ReadWriteMultipleRegisters(countedRegisters(in, pdu));
            case 24 -> fifo(in, pdu);
            case 43 -> encapsulated(in, pdu);
            default -> new ModbusResponse.Raw(new FunctionCode(function), in.bytes(in.remaining()));
        };
    }

    private static CoilValues countedBits(ByteView in, byte[] pdu) {
        int byteCount = in.u8();
        length(byteCount >= 1 && byteCount <= Limits.READ_BITS_MAX / 8 && byteCount == in.remaining(), pdu);
        return CoilValues.of(in.bits(byteCount, byteCount * 8));
    }

    private static RegisterValues countedRegisters(ByteView in, byte[] pdu) {
        int byteCount = in.u8();
        length(byteCount % 2 == 0 && byteCount == in.remaining(), pdu);
        return RegisterValues.of(in.registers(byteCount / 2));
    }

    private static ModbusResponse fileContent(ByteView in, byte[] pdu) {
        int total = in.u8();
        length(total == in.remaining(), pdu);
        List<RegisterValues> records = new ArrayList<>();
        while (in.remaining() > 0) {
            int groupLength = in.u8();
            int type = in.u8();
            length((groupLength & 1) != 0 && groupLength - 1 <= in.remaining(), pdu);
            value(type == Checks.FILE_REFERENCE_TYPE, "reference type", pdu);
            records.add(RegisterValues.of(in.registers(groupLength / 2)));
        }
        return new ModbusResponse.ReadFileRecord(records);
    }

    private static ModbusResponse fifo(ByteView in, byte[] pdu) {
        int byteCount = in.u16();
        int count = in.u16();
        length(count <= Limits.FIFO_MAX && byteCount == 2 + 2 * count && in.remaining() == 2 * count, pdu);
        return new ModbusResponse.ReadFifoQueue(RegisterValues.of(in.registers(count)));
    }

    private static ModbusResponse encapsulated(ByteView in, byte[] pdu) {
        int meiType = in.u8();
        if (meiType != MEI_DEVICE_IDENTIFICATION) {
            return new ModbusResponse.EncapsulatedInterface(meiType, in.bytes(in.remaining()));
        }
        int accessCode = in.u8();
        int conformity = in.u8();
        int more = in.u8();
        value(more == 0 || more == 0xFF, "more follows", pdu);
        int next = in.u8();
        int count = in.u8();
        List<DeviceIdentification.DeviceObject> objects = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            int id = in.u8();
            DataBytes content = in.bytes(in.u8());
            objects.add(new DeviceIdentification.DeviceObject(id, content));
        }
        return new ModbusResponse.ReadDeviceIdentification(accessCode,
                new DeviceIdentification(conformity, more == 0xFF, next, objects));
    }

    private static boolean coil(int value, byte[] pdu) {
        value(value == 0 || value == COIL_ON, "coil value", pdu);
        return value == COIL_ON;
    }

    private static void value(boolean valid, String field, byte[] pdu) {
        if (!valid) {
            throw DecodeException.forRequest(Reason.ILLEGAL_VALUE, 3, field + " not permitted", pdu);
        }
    }

    private static void length(boolean valid, byte[] pdu) {
        if (!valid) {
            throw DecodeException.of(Reason.LENGTH_MISMATCH, "declared length does not agree with the content", pdu);
        }
    }

    private static void address(int start, int quantity, byte[] pdu) {
        if (start + quantity > 0x10000) {
            throw DecodeException.forRequest(Reason.ILLEGAL_ADDRESS, 2, "range past address 65535", pdu);
        }
    }

    private static ByteView open(byte[] pdu) {
        if (pdu.length > Limits.PDU_MAX) {
            throw DecodeException.forRequest(Reason.TOO_LONG, 3, "PDU longer than 253 bytes", pdu);
        }
        return new ByteView(pdu);
    }

    private static ByteBuffer start(int function) {
        return ByteBuffer.allocate(Limits.PDU_MAX).put((byte) function);
    }

    private static byte[] finish(ByteBuffer out) {
        return Arrays.copyOf(out.array(), out.position());
    }

    private static void u16(ByteBuffer out, int... values) {
        for (int value : values) {
            out.putShort((short) value);
        }
    }

    private static void registers(ByteBuffer out, RegisterValues values) {
        for (int i = 0; i < values.size(); i++) {
            out.putShort((short) values.get(i));
        }
    }

    private static void countedRegisters(ByteBuffer out, RegisterValues values) {
        out.put((byte) (2 * values.size()));
        registers(out, values);
    }

    /** Byte count, then the bits; the first item is the least significant bit and unused bits are zero. */
    private static void bits(ByteBuffer out, CoilValues values) {
        byte[] packed = new byte[(values.size() + 7) / 8];
        for (int i = 0; i < values.size(); i++) {
            if (values.get(i)) {
                packed[i / 8] |= (byte) (1 << i % 8);
            }
        }
        out.put((byte) packed.length).put(packed);
    }

    private static void groups(ByteBuffer out, List<FileRecord> groups) {
        out.put((byte) groups.stream().mapToInt(g -> Checks.FILE_REFERENCE_BYTES + 2 * g.data().size()).sum());
        for (FileRecord group : groups) {
            out.put((byte) Checks.FILE_REFERENCE_TYPE);
            u16(out, group.file(), group.record(), group.data().size());
            registers(out, group.data());
        }
    }
}
