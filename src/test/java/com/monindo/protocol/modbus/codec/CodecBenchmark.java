package com.monindo.protocol.modbus.codec;

import com.monindo.protocol.modbus.RegisterValues;
import com.monindo.protocol.modbus.UnitId;

/** A rough measure of the codecs. It is not a test: run its main method. */
public final class CodecBenchmark {

    private static final int ITERATIONS = 2_000_000;

    private CodecBenchmark() {
    }

    public static void main(String[] args) {
        byte[] pdu = PduCodec.encode(new ModbusResponse.ReadHoldingRegisters(RegisterValues.of(new int[125])));
        byte[] tcp = Mbap.encode(1, new UnitId(1), pdu);
        byte[] rtu = RtuFramer.encode(new UnitId(1), pdu);
        for (int round = 0; round < 3; round++) {
            measure("decode 125 registers, MBAP", () -> PduCodec
                    .decodeResponse(Mbap.decode(tcp).pdu().toByteArray(),
                            new ModbusRequest.ReadHoldingRegisters(0, 125).functionCode()).hashCode());
            measure("decode 125 registers, RTU", () -> RtuFramer.decode(rtu).pdu().length());
            measure("decode read request", () -> PduCodec.decodeRequest(new byte[] {3, 0, 0, 0, 125}).hashCode());
        }
    }

    private static void measure(String name, java.util.function.IntSupplier work) {
        long sink = 0;
        long start = System.nanoTime();
        for (int i = 0; i < ITERATIONS; i++) {
            sink += work.getAsInt();
        }
        long perOperation = (System.nanoTime() - start) / ITERATIONS;
        System.out.println(name + ": " + perOperation + " ns/op" + (sink == 42 ? " " : ""));
    }
}
