package com.monindo.protocol.modbus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.monindo.protocol.modbus.kb.Requirement;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

class ValuesTest {

    @Test
    @Tag("security")
    @Requirement({"SEC-VAL-001", "REQ-PDU-004"})
    void valuesRejectWhatIsOutOfRange() {
        assertThat(new Address(0).value()).isZero();
        assertThat(new Address(0xFFFF).value()).isEqualTo(0xFFFF);
        assertThatIllegalArgumentException().isThrownBy(() -> new Address(-1));
        assertThatIllegalArgumentException().isThrownBy(() -> new Address(0x10000));
        Address.requireRange(0xFFFF, 1);
        assertThatIllegalArgumentException().isThrownBy(() -> Address.requireRange(0xFFFF, 2));
        assertThatIllegalArgumentException().isThrownBy(() -> Address.requireRange(0, -1));
        assertThatIllegalArgumentException().isThrownBy(() -> new Quantity(0));
        assertThatIllegalArgumentException().isThrownBy(() -> new Quantity(0x10000));
        assertThat(new Quantity(1).value()).isOne();
        assertThatIllegalArgumentException().isThrownBy(() -> new UnitId(-1));
        assertThatIllegalArgumentException().isThrownBy(() -> new UnitId(256));
        assertThatIllegalArgumentException().isThrownBy(() -> new FunctionCode(0));
        assertThatIllegalArgumentException().isThrownBy(() -> new FunctionCode(128));
        assertThatIllegalArgumentException().isThrownBy(() -> new ExceptionCode(-1));
        assertThatIllegalArgumentException().isThrownBy(() -> new ExceptionCode(256));
        assertThatIllegalArgumentException().isThrownBy(() -> RegisterValues.of(0x10000));
        assertThatIllegalArgumentException().isThrownBy(() -> RegisterValues.of(-1));
        assertThatIllegalArgumentException().isThrownBy(() -> DataBytes.copyOfRange(new byte[2], 1, 3));
    }

    @Test
    @Requirement("REQ-SER-003")
    void serialAddressRanges() {
        assertThat(UnitId.BROADCAST.isSerialSlave()).isFalse();
        assertThat(new UnitId(1).isSerialSlave()).isTrue();
        assertThat(new UnitId(247).isSerialSlave()).isTrue();
        assertThat(new UnitId(248).isSerialSlave()).isFalse();
        assertThat(UnitId.TCP_DIRECT.value()).isEqualTo(255);
    }

    @Test
    @Requirement("REQ-PDU-011")
    void userDefinedRangesAndDefinitions() {
        for (int code = 1; code < 128; code++) {
            boolean user = code >= 65 && code <= 72 || code >= 100 && code <= 110;
            assertThat(new FunctionCode(code).isUserDefined()).isEqualTo(user);
        }
        assertThat(FunctionCode.READ_COILS.definition()).map(FunctionCode.Definition::name).contains("ReadCoils");
        assertThat(new FunctionCode(65).definition()).isEmpty();
        assertThat(ExceptionCode.ILLEGAL_DATA_VALUE.name()).isEqualTo("IllegalDataValue");
        assertThat(new ExceptionCode(9).name()).isEqualTo("Unknown");
        assertThat(new ExceptionCode(9).isDefined()).isFalse();
        assertThat(ExceptionCode.ACKNOWLEDGE.isDefined()).isTrue();
    }

    @Test
    @Tag("security")
    @Requirement("SEC-VAL-001")
    void arraysAreCopiedInAndOut() {
        byte[] bytes = {1, 2};
        DataBytes data = DataBytes.of(bytes);
        bytes[0] = 9;
        data.toByteArray()[1] = 9;
        assertThat(data).isEqualTo(DataBytes.of((byte) 1, (byte) 2)).hasSameHashCodeAs(DataBytes.of((byte) 1, (byte) 2));
        assertThat(data.get(0)).isOne();
        assertThat(data.toString()).contains("0102");

        int[] registers = {1};
        RegisterValues values = RegisterValues.of(registers);
        registers[0] = 9;
        values.toArray()[0] = 9;
        assertThat(values).isEqualTo(RegisterValues.of(1)).hasSameHashCodeAs(RegisterValues.of(1));
        assertThat(values.toString()).contains("1");

        boolean[] coils = {true};
        CoilValues bits = CoilValues.of(coils);
        coils[0] = false;
        bits.toArray()[0] = false;
        assertThat(bits.get(0)).isTrue();
        assertThat(bits).isEqualTo(CoilValues.of(true)).hasSameHashCodeAs(CoilValues.of(true));
        assertThat(bits.toString()).contains("true");

        List<DeviceIdentification.DeviceObject> objects = new ArrayList<>();
        DeviceIdentification identification = new DeviceIdentification(1, false, 0, objects);
        objects.add(new DeviceIdentification.DeviceObject(0, data));
        assertThat(identification.objects()).isEmpty();
        assertThatIllegalArgumentException().isThrownBy(() -> new DeviceIdentification(256, false, 0, List.of()));
        assertThatIllegalArgumentException().isThrownBy(() -> new DeviceIdentification.DeviceObject(256, data));
    }

    @Test
    void wideValuesNeedBothOrders() {
        RegisterValues high = RegisterValues.of(0x1122, 0x3344);
        assertThat(RegisterConversions.toInt32(high, 0, WordOrder.HIGH_WORD_FIRST, RegisterByteOrder.BIG_ENDIAN))
                .isEqualTo(0x11223344);
        assertThat(RegisterConversions.toInt32(high, 0, WordOrder.LOW_WORD_FIRST, RegisterByteOrder.BIG_ENDIAN))
                .isEqualTo(0x33441122);
        assertThat(RegisterConversions.toInt32(high, 0, WordOrder.HIGH_WORD_FIRST, RegisterByteOrder.SWAPPED))
                .isEqualTo(0x22114433);
        for (WordOrder words : WordOrder.values()) {
            for (RegisterByteOrder bytes : RegisterByteOrder.values()) {
                var four = RegisterConversions.fromInt64(0x0102030405060708L, words, bytes);
                assertThat(RegisterConversions.toInt64(four, 0, words, bytes)).isEqualTo(0x0102030405060708L);
                var two = RegisterConversions.fromInt32(-2, words, bytes);
                assertThat(RegisterConversions.toInt32(two, 0, words, bytes)).isEqualTo(-2);
            }
        }
    }

    @Test
    @Tag("security")
    @Requirement("SEC-LOG-001")
    void decodeFailuresShowAShortPrefixOnly() {
        byte[] input = new byte[100];
        DecodeException failure = DecodeException.of(DecodeException.Reason.TOO_LONG, "x", input);
        assertThat(failure.getMessage()).contains("100 bytes").endsWith("...)")
                .hasSizeLessThan(2 * DecodeException.HEX_PREFIX_BYTES + 60);
        assertThat(failure.exceptionCode()).isEmpty();
        assertThat(failure.reason()).isEqualTo(DecodeException.Reason.TOO_LONG);
    }

    @Test
    void exceptionResponseCarriesBothCodes() {
        var failure = new ModbusExceptionResponse(FunctionCode.READ_COILS, ExceptionCode.ILLEGAL_DATA_ADDRESS);
        assertThat(failure.functionCode()).isEqualTo(FunctionCode.READ_COILS);
        assertThat(failure.exceptionCode()).isEqualTo(ExceptionCode.ILLEGAL_DATA_ADDRESS);
        assertThat(failure).hasMessageContaining("IllegalDataAddress");
    }
}
