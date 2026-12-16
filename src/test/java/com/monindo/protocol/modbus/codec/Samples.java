package com.monindo.protocol.modbus.codec;

import com.monindo.protocol.modbus.CoilValues;
import com.monindo.protocol.modbus.DataBytes;
import com.monindo.protocol.modbus.DeviceIdentification;
import com.monindo.protocol.modbus.ExceptionCode;
import com.monindo.protocol.modbus.FileRecord;
import com.monindo.protocol.modbus.FileReference;
import com.monindo.protocol.modbus.FunctionCode;
import com.monindo.protocol.modbus.RegisterValues;
import java.util.HexFormat;
import java.util.List;

/** One valid instance of every request and response, and hexadecimal helpers. */
final class Samples {

    private Samples() {
    }

    static byte[] hex(String text) {
        return HexFormat.of().parseHex(text);
    }

    private static DataBytes data(String text) {
        return DataBytes.of(hex(text));
    }

    static List<ModbusRequest> requests() {
        var group = new FileRecord(4, 7, RegisterValues.of(0x06AF, 0x04BE, 0x100D));
        return List.of(
                new ModbusRequest.ReadCoils(19, 19),
                new ModbusRequest.ReadDiscreteInputs(196, 22),
                new ModbusRequest.ReadHoldingRegisters(107, 3),
                new ModbusRequest.ReadInputRegisters(8, 1),
                new ModbusRequest.WriteSingleCoil(172, true),
                new ModbusRequest.WriteSingleRegister(1, 3),
                new ModbusRequest.ReadExceptionStatus(),
                new ModbusRequest.Diagnostics(0, data("a537")),
                new ModbusRequest.Diagnostics(0x0B, data("0000")),
                new ModbusRequest.GetCommEventCounter(),
                new ModbusRequest.GetCommEventLog(),
                new ModbusRequest.WriteMultipleCoils(19, CoilValues.of(true, false, true, true, false, false,
                        true, true, true, false)),
                new ModbusRequest.WriteMultipleRegisters(1, RegisterValues.of(10, 258)),
                new ModbusRequest.ReportServerId(),
                new ModbusRequest.ReadFileRecord(List.of(new FileReference(4, 1, 2),
                        new FileReference(3, 9, 2))),
                new ModbusRequest.WriteFileRecord(List.of(group)),
                new ModbusRequest.MaskWriteRegister(4, 0xF2, 0x25),
                new ModbusRequest.ReadWriteMultipleRegisters(3, 6, 14, RegisterValues.of(255, 255, 255)),
                new ModbusRequest.ReadFifoQueue(1246),
                new ModbusRequest.ReadDeviceIdentification(1, 0),
                new ModbusRequest.EncapsulatedInterface(13, data("0102")),
                new ModbusRequest.Raw(new FunctionCode(65), data("01")));
    }

    static List<ModbusResponse> responses() {
        var group = new FileRecord(4, 7, RegisterValues.of(0x06AF, 0x04BE, 0x100D));
        var identification = new DeviceIdentification(1, false, 0, List.of(
                new DeviceIdentification.DeviceObject(0, data("41434d45")),
                new DeviceIdentification.DeviceObject(1, data("5031"))));
        CoilValues coils = CoilValues.of(true, false, true, true, false, false, true, true);
        return List.of(
                new ModbusResponse.ReadCoils(coils),
                new ModbusResponse.ReadDiscreteInputs(coils),
                new ModbusResponse.ReadHoldingRegisters(RegisterValues.of(555, 0, 100)),
                new ModbusResponse.ReadInputRegisters(RegisterValues.of(10)),
                new ModbusResponse.WriteSingleCoil(172, false),
                new ModbusResponse.WriteSingleRegister(1, 3),
                new ModbusResponse.ReadExceptionStatus(0x6D),
                new ModbusResponse.Diagnostics(0, data("a537")),
                new ModbusResponse.Diagnostics(0x0B, data("0005")),
                new ModbusResponse.GetCommEventCounter(0xFFFF, 264),
                new ModbusResponse.GetCommEventLog(0, 264, 289, data("2000")),
                new ModbusResponse.WriteMultipleCoils(19, 10),
                new ModbusResponse.WriteMultipleRegisters(1, 2),
                new ModbusResponse.ReportServerId(data("01ff02")),
                new ModbusResponse.ReadFileRecord(List.of(RegisterValues.of(0x0DFE, 0x20),
                        RegisterValues.of(0x33CD, 0x40))),
                new ModbusResponse.WriteFileRecord(List.of(group)),
                new ModbusResponse.MaskWriteRegister(4, 0xF2, 0x25),
                new ModbusResponse.ReadWriteMultipleRegisters(RegisterValues.of(254, 2765)),
                new ModbusResponse.ReadFifoQueue(RegisterValues.of(440, 4740)),
                new ModbusResponse.ReadDeviceIdentification(1, identification),
                new ModbusResponse.EncapsulatedInterface(13, data("0102")),
                new ModbusResponse.Raw(new FunctionCode(65), data("01")),
                new ModbusResponse.Failure(FunctionCode.READ_COILS, ExceptionCode.ILLEGAL_DATA_ADDRESS));
    }
}
