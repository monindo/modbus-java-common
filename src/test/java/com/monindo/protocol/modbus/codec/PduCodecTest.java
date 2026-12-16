package com.monindo.protocol.modbus.codec;

import static com.monindo.protocol.modbus.codec.Samples.hex;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.monindo.protocol.modbus.CoilValues;
import com.monindo.protocol.modbus.DataBytes;
import com.monindo.protocol.modbus.DecodeException;
import com.monindo.protocol.modbus.ExceptionCode;
import com.monindo.protocol.modbus.FileReference;
import com.monindo.protocol.modbus.FunctionCode;
import com.monindo.protocol.modbus.RegisterValues;
import com.monindo.protocol.modbus.kb.Requirement;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

class PduCodecTest {

    @Test
    void everyRequestSurvivesTheRoundTrip() {
        for (ModbusRequest request : Samples.requests()) {
            assertThat(PduCodec.decodeRequest(PduCodec.encode(request))).isEqualTo(request);
        }
    }

    @Test
    void everyResponseSurvivesTheRoundTrip() {
        for (ModbusResponse response : Samples.responses()) {
            assertThat(PduCodec.decodeResponse(PduCodec.encode(response), response.functionCode()))
                    .isEqualTo(response);
        }
    }

    @Test
    @Tag("security")
    @Requirement("SEC-DEC-001")
    void everyTruncationAndExtensionIsRefusedOrStillValid() {
        for (ModbusRequest request : Samples.requests()) {
            byte[] pdu = PduCodec.encode(request);
            for (int length = 0; length <= pdu.length + 1; length++) {
                decodes(java.util.Arrays.copyOf(pdu, length), request.functionCode());
            }
        }
        for (ModbusResponse response : Samples.responses()) {
            byte[] pdu = PduCodec.encode(response);
            for (int length = 0; length <= pdu.length + 1; length++) {
                decodes(java.util.Arrays.copyOf(pdu, length), response.functionCode());
            }
        }
    }

    /** Any outcome but an unchecked exception other than DecodeException. */
    private static void decodes(byte[] pdu, FunctionCode function) {
        try {
            PduCodec.decodeRequest(pdu);
        } catch (DecodeException expected) {
            assertThat(expected.reason()).isNotNull();
        }
        try {
            PduCodec.decodeResponse(pdu, function);
        } catch (DecodeException expected) {
            assertThat(expected.reason()).isNotNull();
        }
    }

    private static void answers(String request, ExceptionCode code) {
        assertThat(RequestValidator.validate(hex(request))).as(request).contains(code);
    }

    private static void accepts(String request) {
        assertThat(RequestValidator.validate(hex(request))).as(request).isEmpty();
    }

    @Test
    @Requirement({"REQ-BITS-001", "REQ-BITS-004", "REQ-REG-001", "REQ-REG-002", "REQ-PDU-008", "REQ-PDU-009"})
    void readQuantityLimits() {
        for (String function : List.of("01", "02")) {
            accepts(function + "00000001");
            accepts(function + "000007d0");
            answers(function + "00000000", ExceptionCode.ILLEGAL_DATA_VALUE);
            answers(function + "000007d1", ExceptionCode.ILLEGAL_DATA_VALUE);
        }
        for (String function : List.of("03", "04")) {
            accepts(function + "00000001");
            accepts(function + "0000007d");
            accepts(function + "ff83007d");
            answers(function + "00000000", ExceptionCode.ILLEGAL_DATA_VALUE);
            answers(function + "0000007e", ExceptionCode.ILLEGAL_DATA_VALUE);
            answers(function + "ff84007d", ExceptionCode.ILLEGAL_DATA_ADDRESS);
            // The value is checked before the address.
            answers(function + "ffff007e", ExceptionCode.ILLEGAL_DATA_VALUE);
        }
    }

    @Test
    @Requirement({"REQ-BITS-005", "REQ-BITS-007", "REQ-REG-004", "REQ-REG-008", "REQ-PDU-009"})
    void writeLimits() {
        accepts("05000000" + "00");
        answers("0500000100", ExceptionCode.ILLEGAL_DATA_VALUE);

        accepts("0f000007b0f6" + "00".repeat(246));
        answers("0f000007b1f7" + "00".repeat(247), ExceptionCode.ILLEGAL_DATA_VALUE);
        answers("0f0000000000", ExceptionCode.ILLEGAL_DATA_VALUE);
        answers("0f00000009" + "01ff", ExceptionCode.ILLEGAL_DATA_VALUE);
        answers("0f00000008" + "02ff", ExceptionCode.ILLEGAL_DATA_VALUE);
        answers("0fffff0002" + "0103", ExceptionCode.ILLEGAL_DATA_ADDRESS);

        accepts("100000007bf6" + "00".repeat(246));
        answers("100000007cf8" + "00".repeat(248), ExceptionCode.ILLEGAL_DATA_VALUE);
        answers("10ffff000204" + "00000000", ExceptionCode.ILLEGAL_DATA_ADDRESS);
        answers("1000000002040000", ExceptionCode.ILLEGAL_DATA_VALUE);

        accepts("170000007d" + "00000079f2" + "00".repeat(242));
        answers("170000007e" + "0000000102" + "0000", ExceptionCode.ILLEGAL_DATA_VALUE);
        answers("1700000001" + "0000007af4" + "00".repeat(244), ExceptionCode.ILLEGAL_DATA_VALUE);
        answers("17ffff0002" + "0000000102" + "0000", ExceptionCode.ILLEGAL_DATA_ADDRESS);
        answers("1700000001" + "ffff000204" + "00000000", ExceptionCode.ILLEGAL_DATA_ADDRESS);
    }

    @Test
    @Requirement({"REQ-FILE-001", "REQ-FILE-002", "REQ-FILE-004"})
    void fileRecordRules() {
        accepts("1407" + "06" + "0001" + "270f" + "0001");
        answers("1407" + "07" + "0001" + "0000" + "0001", ExceptionCode.ILLEGAL_DATA_ADDRESS);
        answers("1407" + "06" + "0000" + "0000" + "0001", ExceptionCode.ILLEGAL_DATA_ADDRESS);
        answers("1407" + "06" + "0001" + "270f" + "0002", ExceptionCode.ILLEGAL_DATA_ADDRESS);
        answers("1407" + "06" + "0001" + "0000" + "0000", ExceptionCode.ILLEGAL_DATA_VALUE);
        answers("1406" + "060001000000", ExceptionCode.ILLEGAL_DATA_VALUE);
        answers("1408" + "06000100000001" + "00", ExceptionCode.ILLEGAL_DATA_VALUE);
        // 36 references are 252 bytes: more than the 245 that the standard permits.
        answers("14fc" + "06000100000001".repeat(36), ExceptionCode.ILLEGAL_DATA_VALUE);
        // The answer to one range of 125 registers does not fit in a PDU.
        answers("1407" + "06" + "0001" + "0000" + "007d", ExceptionCode.ILLEGAL_DATA_VALUE);

        accepts("1509" + "06" + "0001" + "0000" + "0001" + "0000");
        answers("1508" + "06000100000001" + "00", ExceptionCode.ILLEGAL_DATA_VALUE);
        answers("150900000100000001" + "0000", ExceptionCode.ILLEGAL_DATA_ADDRESS);
        assertThatIllegalArgumentException().isThrownBy(() -> new FileReference(0, 0, 1));
        assertThatIllegalArgumentException().isThrownBy(() -> new FileReference(65536, 0, 1));
        assertThatIllegalArgumentException().isThrownBy(() -> new FileReference(1, 10000, 1));
        assertThatIllegalArgumentException().isThrownBy(() -> new ModbusRequest.ReadFileRecord(List.of()));
        assertThatIllegalArgumentException().isThrownBy(() -> new ModbusRequest.WriteFileRecord(List.of()));
        assertThatIllegalArgumentException().isThrownBy(() -> new ModbusResponse.ReadFileRecord(List.of()));
        assertThatIllegalArgumentException().isThrownBy(
                () -> new ModbusResponse.ReadFileRecord(Collections.nCopies(63, RegisterValues.of(1))));
    }

    @Test
    @Requirement({"REQ-MEI-001", "REQ-MEI-002", "REQ-DIAG-002", "REQ-PDU-002", "REQ-PDU-007"})
    void functionAndSubFunctionRules() {
        accepts("2b0e0100");
        accepts("2b0e0480");
        answers("2b0e0000", ExceptionCode.ILLEGAL_DATA_VALUE);
        answers("2b0e0500", ExceptionCode.ILLEGAL_DATA_VALUE);
        accepts("2b0d00");
        answers("2b0f00", ExceptionCode.ILLEGAL_FUNCTION);
        answers("00", ExceptionCode.ILLEGAL_FUNCTION);
        answers("8300", ExceptionCode.ILLEGAL_FUNCTION);
        answers("09", ExceptionCode.ILLEGAL_FUNCTION);
        accepts("080000");
        accepts("080000" + "00".repeat(250));
        answers("080001000000", ExceptionCode.ILLEGAL_DATA_VALUE);
        answers("", ExceptionCode.ILLEGAL_DATA_VALUE);
    }

    @Test
    @Tag("security")
    @Requirement({"SEC-DEC-004", "REQ-PDU-001"})
    void nothingLongerThanAPduIsDecoded() {
        byte[] pdu = new byte[Limits.PDU_MAX + 1];
        pdu[0] = 65;
        assertThatExceptionOfType(DecodeException.class).isThrownBy(() -> PduCodec.decodeRequest(pdu))
                .matches(e -> e.reason() == DecodeException.Reason.TOO_LONG);
        assertThatExceptionOfType(DecodeException.class)
                .isThrownBy(() -> PduCodec.decodeResponse(pdu, new FunctionCode(65)));
        assertThat(PduCodec.encode(new ModbusRequest.Raw(new FunctionCode(65),
                DataBytes.of(new byte[Limits.PDU_MAX - 1])))).hasSize(Limits.PDU_MAX);
        assertThatIllegalArgumentException().isThrownBy(
                () -> new ModbusRequest.Raw(new FunctionCode(65), DataBytes.of(new byte[Limits.PDU_MAX])));
    }

    @Test
    @Tag("security")
    @Requirement({"SEC-DEC-002", "SEC-DEC-003"})
    void declaredLengthsThatLieAreRefused() {
        refused("03ff", FunctionCode.READ_HOLDING_REGISTERS);
        refused("0301 00", FunctionCode.READ_HOLDING_REGISTERS);
        refused("0302000000", FunctionCode.READ_HOLDING_REGISTERS);
        refused("0300", FunctionCode.READ_HOLDING_REGISTERS);
        refused("0100", FunctionCode.READ_COILS);
        refused("01fb" + "00".repeat(251), FunctionCode.READ_COILS);
        refused("0c05" + "0000000000", FunctionCode.GET_COMM_EVENT_LOG);
        refused("0c47" + "00".repeat(71), FunctionCode.GET_COMM_EVENT_LOG);
        refused("11ff", FunctionCode.REPORT_SERVER_ID);
        refused("1404" + "0506" + "0000", FunctionCode.READ_FILE_RECORD);
        refused("1404" + "0306" + "0000" + "00", FunctionCode.READ_FILE_RECORD);
        refused("1402" + "0206", FunctionCode.READ_FILE_RECORD);
        refused("1404" + "0307" + "0000", FunctionCode.READ_FILE_RECORD);
        refused("18ffff001f", FunctionCode.READ_FIFO_QUEUE);
        refused("180042" + "0020" + "00".repeat(64), FunctionCode.READ_FIFO_QUEUE);
        refused("2b0e010100000100ff41", FunctionCode.ENCAPSULATED_INTERFACE);
        refused("2b0e010101000000", FunctionCode.ENCAPSULATED_INTERFACE);
        refused("0700 00", FunctionCode.READ_EXCEPTION_STATUS);
        refused("0b00010000", FunctionCode.GET_COMM_EVENT_COUNTER);
        refused("0f00000000", FunctionCode.WRITE_MULTIPLE_COILS);
        refused("100000007c", FunctionCode.WRITE_MULTIPLE_REGISTERS);
        refused("81", FunctionCode.READ_COILS);
        refused("810200", FunctionCode.READ_COILS);
        refused("020100", FunctionCode.READ_COILS);
    }

    private static void refused(String response, FunctionCode function) {
        assertThatExceptionOfType(DecodeException.class).as(response)
                .isThrownBy(() -> PduCodec.decodeResponse(hex(response.replace(" ", "")), function));
    }

    @Test
    @Requirement({"REQ-BITS-002", "REQ-BITS-003"})
    void coilsArePackedLeastSignificantBitFirstAndPadded() {
        CoilValues nine = CoilValues.of(true, false, false, false, false, false, false, false, true);
        assertThat(PduCodec.encode(new ModbusResponse.ReadCoils(nine))).isEqualTo(hex("01020101"));
        assertThat(PduCodec.encode(new ModbusRequest.WriteMultipleCoils(0, nine))).isEqualTo(hex("0f00000009020101"));
        // Padding bits that a peer sets do not become coils.
        var request = (ModbusRequest.WriteMultipleCoils) PduCodec.decodeRequest(hex("0f0000000101ff"));
        assertThat(request.values()).isEqualTo(CoilValues.of(true));
    }

    @Test
    @Requirement("REQ-REG-006")
    void maskWriteFollowsTheFormula() {
        var mask = new ModbusRequest.MaskWriteRegister(4, 0x00F2, 0x0025);
        assertThat(mask.apply(0x0012)).isEqualTo(0x0017);
        assertThatIllegalArgumentException().isThrownBy(() -> mask.apply(0x10000));
    }

    @Test
    @Requirement({"REQ-REG-010", "REQ-REG-004"})
    void responseLimits() {
        new ModbusResponse.ReadFifoQueue(RegisterValues.of(new int[31]));
        new ModbusResponse.ReadFifoQueue(RegisterValues.of());
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new ModbusResponse.ReadFifoQueue(RegisterValues.of(new int[32])));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new ModbusResponse.WriteMultipleRegisters(0, 124));
        assertThatIllegalArgumentException().isThrownBy(() -> new ModbusResponse.ReadExceptionStatus(256));
        assertThatIllegalArgumentException().isThrownBy(() -> new ModbusResponse.GetCommEventCounter(1, 0));
        assertThatIllegalArgumentException().isThrownBy(
                () -> new ModbusResponse.GetCommEventLog(0, 0, 0, DataBytes.of(new byte[65])));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new ModbusResponse.ReportServerId(DataBytes.of(new byte[252])));
    }

    @Test
    @Tag("security")
    @Requirement("SEC-VAL-001")
    void requestsRejectInvalidFields() {
        assertThatIllegalArgumentException().isThrownBy(() -> new ModbusRequest.ReadCoils(0, 2001));
        assertThatIllegalArgumentException().isThrownBy(() -> new ModbusRequest.ReadHoldingRegisters(0xFFFF, 2));
        assertThatIllegalArgumentException().isThrownBy(() -> new ModbusRequest.WriteSingleRegister(0, 65536));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new ModbusRequest.WriteMultipleCoils(0, CoilValues.of()));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new ModbusRequest.WriteMultipleRegisters(0, RegisterValues.of(new int[124])));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new ModbusRequest.ReadDeviceIdentification(1, 256));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new ModbusRequest.EncapsulatedInterface(14, DataBytes.of()));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new ModbusRequest.Raw(FunctionCode.READ_COILS, DataBytes.of()));
    }
}
