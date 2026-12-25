package com.monindo.protocol.modbus;

import static com.monindo.protocol.modbus.WordOrder.ABCD;
import static com.monindo.protocol.modbus.WordOrder.BADC;
import static com.monindo.protocol.modbus.WordOrder.CDAB;
import static com.monindo.protocol.modbus.WordOrder.DCBA;
import static java.nio.charset.StandardCharsets.ISO_8859_1;
import static java.nio.charset.StandardCharsets.US_ASCII;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.monindo.protocol.modbus.kb.Requirement;
import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

class DataTypesTest {

    // The expected registers are written by hand from the byte names A to H; they do not come from the code.

    @Test
    void ordersPlaceTheBytesOfA32BitValue() {
        Map<WordOrder, RegisterValues> expected = Map.of(
                ABCD, RegisterValues.of(0x1122, 0x3344),
                CDAB, RegisterValues.of(0x3344, 0x1122),
                BADC, RegisterValues.of(0x2211, 0x4433),
                DCBA, RegisterValues.of(0x4433, 0x2211));
        assertThat(expected).hasSize(WordOrder.values().length);
        expected.forEach((order, registers) -> {
            assertThat(registers.getInt32(0, order)).isEqualTo(0x11223344);
            assertThat(registers.getUint32(0, order)).isEqualTo(0x11223344L);
            assertThat(RegisterValues.builder().putInt32(0x11223344, order).build()).isEqualTo(registers);
        });
    }

    @Test
    void ordersPlaceTheBytesOfAFloat() {
        // 123.456f is 0x42F6E979 in IEEE 754 single precision.
        Map<WordOrder, RegisterValues> expected = Map.of(
                ABCD, RegisterValues.of(0x42F6, 0xE979),
                CDAB, RegisterValues.of(0xE979, 0x42F6),
                BADC, RegisterValues.of(0xF642, 0x79E9),
                DCBA, RegisterValues.of(0x79E9, 0xF642));
        expected.forEach((order, registers) -> {
            assertThat(registers.getFloat(0, order)).isEqualTo(123.456f);
            assertThat(RegisterValues.builder().putFloat(123.456f, order).build()).isEqualTo(registers);
        });
    }

    @Test
    void ordersPlaceTheBytesOfA64BitValue() {
        Map<WordOrder, RegisterValues> expected = Map.of(
                ABCD, RegisterValues.of(0x0102, 0x0304, 0x0506, 0x0708),
                CDAB, RegisterValues.of(0x0708, 0x0506, 0x0304, 0x0102),
                BADC, RegisterValues.of(0x0201, 0x0403, 0x0605, 0x0807),
                DCBA, RegisterValues.of(0x0807, 0x0605, 0x0403, 0x0201));
        expected.forEach((order, registers) -> {
            assertThat(registers.getInt64(0, order)).isEqualTo(0x0102030405060708L);
            assertThat(RegisterValues.builder().putInt64(0x0102030405060708L, order).build()).isEqualTo(registers);
        });
        // 123.456 is 0x405EDD2F1A9FBE77 in IEEE 754 double precision.
        assertThat(RegisterValues.of(0x405E, 0xDD2F, 0x1A9F, 0xBE77).getDouble(0, ABCD)).isEqualTo(123.456);
        assertThat(RegisterValues.of(0xBE77, 0x1A9F, 0xDD2F, 0x405E).getDouble(0, CDAB)).isEqualTo(123.456);
        assertThat(RegisterValues.builder().putDouble(123.456, DCBA).build())
                .isEqualTo(RegisterValues.of(0x77BE, 0x9F1A, 0x2FDD, 0x5E40));
    }

    @Test
    void sixteenBitValuesUseOnlyTheBytePart() {
        RegisterValues register = RegisterValues.of(0x1234);
        assertThat(register.getUint16(0, ABCD)).isEqualTo(0x1234);
        assertThat(register.getUint16(0, CDAB)).isEqualTo(0x1234);
        assertThat(register.getUint16(0, BADC)).isEqualTo(0x3412);
        assertThat(register.getUint16(0, DCBA)).isEqualTo(0x3412);
        assertThat(RegisterValues.builder().putUint16(0x1234, CDAB).putUint16(0x1234, DCBA).build())
                .isEqualTo(RegisterValues.of(0x1234, 0x3412));
        assertThat(RegisterValues.builder().put(0x1234).build()).isEqualTo(register);
    }

    @Test
    void signednessFollowsTheType() {
        RegisterValues ones = RegisterValues.of(0xFFFF, 0xFFFF, 0xFFFF, 0xFFFF);
        assertThat(ones.getInt16(0, ABCD)).isEqualTo(-1);
        assertThat(ones.getUint16(0, ABCD)).isEqualTo(0xFFFF);
        assertThat(ones.getInt32(0, ABCD)).isEqualTo(-1);
        assertThat(ones.getUint32(0, ABCD)).isEqualTo(4_294_967_295L);
        assertThat(ones.getInt64(0, ABCD)).isEqualTo(-1L);
        assertThat(Long.toUnsignedString(ones.getInt64(0, ABCD))).isEqualTo("18446744073709551615");
        assertThat(RegisterValues.of(0x8000).getInt16(0, ABCD)).isEqualTo(-32768);
        assertThat(RegisterValues.of(0x0080).getInt16(0, BADC)).isEqualTo(-32768);
        assertThat(RegisterValues.builder().putInt16(-2, ABCD).build()).isEqualTo(RegisterValues.of(0xFFFE));
        assertThat(RegisterValues.builder().putInt64(Long.parseUnsignedLong("18446744073709551614"), ABCD).build())
                .isEqualTo(RegisterValues.of(0xFFFF, 0xFFFF, 0xFFFF, 0xFFFE));
    }

    @Test
    void valuesSurviveARoundTripInEveryOrder() {
        int[] int16 = {Short.MIN_VALUE, -1, 0, Short.MAX_VALUE};
        int[] uint16 = {0, 1, 0xFFFF};
        int[] int32 = {Integer.MIN_VALUE, -1, 0, Integer.MAX_VALUE};
        long[] uint32 = {0, 1, 0xFFFF_FFFFL};
        long[] int64 = {Long.MIN_VALUE, -1, 0, Long.MAX_VALUE};
        int[] floatBits = {Float.floatToRawIntBits(-0.0f), Float.floatToRawIntBits(Float.POSITIVE_INFINITY),
            Float.floatToRawIntBits(Float.NEGATIVE_INFINITY), Float.floatToRawIntBits(Float.MIN_VALUE),
            0x7FC0_0001};
        long[] doubleBits = {Double.doubleToRawLongBits(-0.0), Double.doubleToRawLongBits(Double.POSITIVE_INFINITY),
            Double.doubleToRawLongBits(Double.NEGATIVE_INFINITY), Double.doubleToRawLongBits(Double.MAX_VALUE),
            0x7FF8_0000_0000_0001L};
        for (WordOrder order : WordOrder.values()) {
            RegisterValues.Builder builder = RegisterValues.builder();
            for (int v : int16) {
                builder.putInt16(v, order);
            }
            for (int v : uint16) {
                builder.putUint16(v, order);
            }
            for (int v : int32) {
                builder.putInt32(v, order);
            }
            for (long v : uint32) {
                builder.putUint32(v, order);
            }
            for (long v : int64) {
                builder.putInt64(v, order);
            }
            for (int v : floatBits) {
                builder.putFloat(Float.intBitsToFloat(v), order);
            }
            for (long v : doubleBits) {
                builder.putDouble(Double.longBitsToDouble(v), order);
            }
            RegisterValues values = builder.build();
            int at = 0;
            for (int v : int16) {
                assertThat(values.getInt16(at++, order)).isEqualTo(v);
            }
            for (int v : uint16) {
                assertThat(values.getUint16(at++, order)).isEqualTo(v);
            }
            for (int v : int32) {
                assertThat(values.getInt32(at, order)).isEqualTo(v);
                at += 2;
            }
            for (long v : uint32) {
                assertThat(values.getUint32(at, order)).isEqualTo(v);
                at += 2;
            }
            for (long v : int64) {
                assertThat(values.getInt64(at, order)).isEqualTo(v);
                at += 4;
            }
            for (int v : floatBits) {
                assertThat(Float.floatToRawIntBits(values.getFloat(at, order))).isEqualTo(v);
                at += 2;
            }
            for (long v : doubleBits) {
                assertThat(Double.doubleToRawLongBits(values.getDouble(at, order))).isEqualTo(v);
                at += 4;
            }
            assertThat(at).isEqualTo(values.size());
        }
    }

    @Test
    void decimalsAreExact() {
        RegisterValues raw = RegisterValues.of(2345);
        assertThat(raw.getDecimal(0, IntegerType.INT16, ABCD, 1)).isEqualTo(new BigDecimal("234.5"));
        assertThat(raw.getDecimal(0, IntegerType.INT16, ABCD, -2)).isEqualByComparingTo("234500");
        assertThat(raw.getDecimal(0, IntegerType.UINT16, ABCD, 0)).isEqualTo(new BigDecimal("2345"));
        RegisterValues negative = RegisterValues.of(0xFFF6);
        assertThat(negative.getDecimal(0, IntegerType.INT16, ABCD, 1)).isEqualTo(new BigDecimal("-1.0"));
        assertThat(negative.getDecimal(0, IntegerType.UINT16, ABCD, 1)).isEqualTo(new BigDecimal("6552.6"));
        RegisterValues ones = RegisterValues.of(0xFFFF, 0xFFFF, 0xFFFF, 0xFFFF);
        assertThat(ones.getDecimal(0, IntegerType.INT32, ABCD, 2)).isEqualTo(new BigDecimal("-0.01"));
        assertThat(ones.getDecimal(0, IntegerType.UINT32, ABCD, 2)).isEqualTo(new BigDecimal("42949672.95"));
        assertThat(ones.getDecimal(0, IntegerType.INT64, ABCD, 10)).isEqualTo(new BigDecimal("-0.0000000001"));

        assertThat(RegisterValues.builder()
                .putDecimal(new BigDecimal("21.5"), IntegerType.INT16, ABCD, 1)
                .putDecimal(new BigDecimal("21.50"), IntegerType.UINT16, ABCD, 1)
                .putDecimal(new BigDecimal("0.10"), IntegerType.UINT16, ABCD, 1)
                .putDecimal(new BigDecimal("1E+3"), IntegerType.UINT16, ABCD, -2)
                .putDecimal(new BigDecimal("0E+1000000"), IntegerType.INT16, ABCD, 1)
                .putDecimal(new BigDecimal("-3276.8"), IntegerType.INT16, ABCD, 1)
                .build()).isEqualTo(RegisterValues.of(215, 215, 1, 10, 0, 0x8000));
        assertThat(RegisterValues.builder().putDecimal(new BigDecimal("-1234.56"), IntegerType.INT32, CDAB, 2).build()
                .getDecimal(0, IntegerType.INT32, CDAB, 2)).isEqualTo(new BigDecimal("-1234.56"));
        assertThat(RegisterValues.builder()
                .putDecimal(BigDecimal.valueOf(Long.MAX_VALUE), IntegerType.INT64, ABCD, 0)
                .putDecimal(BigDecimal.valueOf(Long.MIN_VALUE, 10), IntegerType.INT64, ABCD, 10)
                .build().toArray()).containsExactly(0x7FFF, 0xFFFF, 0xFFFF, 0xFFFF, 0x8000, 0, 0, 0);
    }

    @Test
    @Tag("security")
    @Requirement("SEC-VAL-001")
    void writesRefuseWhatDoesNotFit() {
        RegisterValues.Builder builder = RegisterValues.builder();
        assertThatIllegalArgumentException().isThrownBy(() -> builder.put(-1));
        assertThatIllegalArgumentException().isThrownBy(() -> builder.put(0x10000));
        assertThatIllegalArgumentException().isThrownBy(() -> builder.putInt16(32768, ABCD));
        assertThatIllegalArgumentException().isThrownBy(() -> builder.putInt16(-32769, ABCD));
        assertThatIllegalArgumentException().isThrownBy(() -> builder.putUint16(-1, ABCD));
        assertThatIllegalArgumentException().isThrownBy(() -> builder.putUint16(0x10000, ABCD));
        assertThatIllegalArgumentException().isThrownBy(() -> builder.putUint32(-1, ABCD));
        assertThatIllegalArgumentException().isThrownBy(() -> builder.putUint32(0x1_0000_0000L, ABCD));

        assertThatIllegalArgumentException()
                .isThrownBy(() -> builder.putDecimal(new BigDecimal("21.55"), IntegerType.INT16, ABCD, 1))
                .withMessageContaining("multiple of 0.1");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> builder.putDecimal(new BigDecimal("150"), IntegerType.INT16, ABCD, -2))
                .withMessageContaining("multiple of 100");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> builder.putDecimal(new BigDecimal("0.05"), IntegerType.INT16, ABCD, 1));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> builder.putDecimal(new BigDecimal("3276.8"), IntegerType.INT16, ABCD, 1))
                .withMessageContaining("out of range");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> builder.putDecimal(new BigDecimal("-0.1"), IntegerType.UINT16, ABCD, 1));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> builder.putDecimal(new BigDecimal("9223372036854775808"), IntegerType.INT64, ABCD,
                        0));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> builder.putDecimal(new BigDecimal("1E+19"), IntegerType.INT64, ABCD, 0));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> builder.putDecimal(BigDecimal.ONE, IntegerType.INT16, ABCD, 11));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> builder.putDecimal(BigDecimal.ONE, IntegerType.INT16, ABCD, -11));
        // Small values with a huge exponent are refused before any arithmetic on their digits.
        assertThatIllegalArgumentException()
                .isThrownBy(() -> builder.putDecimal(new BigDecimal("1E+1000000"), IntegerType.INT64, ABCD, 0));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> builder.putDecimal(new BigDecimal("1E-1000000"), IntegerType.INT64, ABCD, 0));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> builder.putDecimal(new BigDecimal("1E+2147483647"), IntegerType.INT64, ABCD, 10));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> builder.putDecimal(new BigDecimal("1E-2147483647"), IntegerType.INT64, ABCD, -10));

        assertThatIllegalArgumentException().isThrownBy(() -> builder.putString("ABC", 1, ABCD, US_ASCII))
                .withMessageContaining("3 bytes");
        assertThatIllegalArgumentException().isThrownBy(() -> builder.putString("é", 1, ABCD, US_ASCII));
        assertThatIllegalArgumentException().isThrownBy(() -> builder.putString("\uD800", 1, ABCD, UTF_8));
        assertThatIllegalArgumentException().isThrownBy(() -> builder.putString("", 0, ABCD, US_ASCII));

        assertThatNullPointerException().isThrownBy(() -> builder.putInt32(1, null));
        assertThatNullPointerException().isThrownBy(() -> builder.putString(null, 1, ABCD, US_ASCII));
        assertThatNullPointerException().isThrownBy(() -> builder.putString("A", 1, null, US_ASCII));
        assertThatNullPointerException().isThrownBy(() -> builder.putString("A", 1, ABCD, null));
        assertThatNullPointerException().isThrownBy(() -> builder.putDecimal(null, IntegerType.INT16, ABCD, 0));
        assertThatNullPointerException().isThrownBy(() -> builder.putDecimal(BigDecimal.ONE, null, ABCD, 0));
        assertThatNullPointerException()
                .isThrownBy(() -> builder.putDecimal(BigDecimal.ONE, IntegerType.INT16, null, 0));
        assertThat(builder.build().size()).as("a refused value adds nothing").isZero();
    }

    @Test
    void stringsUseTheBytePartAndEndAtTheFirstZeroByte() {
        assertThat(RegisterValues.of(0x4142, 0x4300, 0x4444).getString(0, 3, ABCD, US_ASCII)).isEqualTo("ABC");
        assertThat(RegisterValues.of(0x4142, 0x4300).getString(0, 2, CDAB, US_ASCII)).isEqualTo("ABC");
        assertThat(RegisterValues.of(0x4241, 0x0043).getString(0, 2, BADC, US_ASCII)).isEqualTo("ABC");
        assertThat(RegisterValues.of(0x4241, 0x0043).getString(0, 2, DCBA, US_ASCII)).isEqualTo("ABC");
        assertThat(RegisterValues.of(0x0000, 0x4142).getString(1, 1, ABCD, US_ASCII)).isEqualTo("AB");
        assertThat(RegisterValues.of(0x0041).getString(0, 1, ABCD, US_ASCII)).isEmpty();
        assertThat(RegisterValues.of(0x4142).getString(0, 0, ABCD, US_ASCII)).isEmpty();
        assertThat(RegisterValues.of(0xE900).getString(0, 1, ABCD, ISO_8859_1)).isEqualTo("é");
        assertThat(RegisterValues.of(0xFF00).getString(0, 1, ABCD, US_ASCII)).isEqualTo("\uFFFD");

        assertThat(RegisterValues.builder().putString("ABC", 3, ABCD, US_ASCII).build())
                .isEqualTo(RegisterValues.of(0x4142, 0x4300, 0x0000));
        assertThat(RegisterValues.builder().putString("ABC", 3, BADC, US_ASCII).build())
                .isEqualTo(RegisterValues.of(0x4241, 0x0043, 0x0000));
        assertThat(RegisterValues.builder().putString("ABCD", 2, ABCD, US_ASCII).build())
                .isEqualTo(RegisterValues.of(0x4142, 0x4344));
        RegisterValues utf8 = RegisterValues.builder().putString("Zürich", 4, DCBA, UTF_8).build();
        assertThat(utf8.getString(0, 4, DCBA, UTF_8)).isEqualTo("Zürich");
    }

    @Test
    void gettersCheckTheirArguments() {
        RegisterValues three = RegisterValues.of(1, 2, 3);
        assertThatThrownBy(() -> three.getInt32(2, ABCD)).isInstanceOf(IndexOutOfBoundsException.class);
        assertThatThrownBy(() -> three.getInt64(0, ABCD)).isInstanceOf(IndexOutOfBoundsException.class);
        assertThatThrownBy(() -> three.getFloat(-1, ABCD)).isInstanceOf(IndexOutOfBoundsException.class);
        assertThatThrownBy(() -> three.getDouble(0, ABCD)).isInstanceOf(IndexOutOfBoundsException.class);
        assertThatThrownBy(() -> three.getUint16(3, ABCD)).isInstanceOf(IndexOutOfBoundsException.class);
        assertThatThrownBy(() -> three.getDecimal(2, IntegerType.UINT32, ABCD, 0))
                .isInstanceOf(IndexOutOfBoundsException.class);
        assertThatThrownBy(() -> three.getString(2, 2, ABCD, US_ASCII)).isInstanceOf(IndexOutOfBoundsException.class);
        assertThatThrownBy(() -> three.getString(0, -1, ABCD, US_ASCII))
                .isInstanceOf(IndexOutOfBoundsException.class);
        assertThatNullPointerException().isThrownBy(() -> three.getUint16(0, null));
        assertThatNullPointerException().isThrownBy(() -> three.getDecimal(0, null, ABCD, 0));
        assertThatNullPointerException().isThrownBy(() -> three.getString(0, 1, null, US_ASCII));
        assertThatNullPointerException().isThrownBy(() -> three.getString(0, 1, ABCD, null));
        assertThatIllegalArgumentException().isThrownBy(() -> three.getDecimal(0, IntegerType.INT16, ABCD, 11));
        assertThatIllegalArgumentException().isThrownBy(() -> three.getDecimal(0, IntegerType.INT16, ABCD, -11));
        assertThat(IntegerType.INT16.registers()).isOne();
        assertThat(IntegerType.UINT32.registers()).isEqualTo(2);
        assertThat(IntegerType.INT64.registers()).isEqualTo(4);
    }

    @Test
    @Tag("security")
    void builderHoldsAtMost65536Registers() {
        RegisterValues.Builder builder = RegisterValues.builder();
        for (int i = 0; i < 0x10000; i++) {
            builder.put(i);
        }
        RegisterValues all = builder.build();
        assertThat(all.size()).isEqualTo(0x10000);
        assertThat(all.get(0xFFFF)).isEqualTo(0xFFFF);
        assertThatIllegalStateException().isThrownBy(() -> builder.put(0));

        RegisterValues.Builder almostFull = RegisterValues.builder();
        for (int i = 0; i < 0xFFFF; i++) {
            almostFull.put(0);
        }
        assertThatIllegalStateException().isThrownBy(() -> almostFull.putInt32(1, ABCD));
        assertThatIllegalStateException().isThrownBy(() -> almostFull.putString("A", 2, ABCD, US_ASCII));
        assertThatIllegalStateException()
                .isThrownBy(() -> RegisterValues.builder().putString("A", Integer.MAX_VALUE, ABCD, US_ASCII));
        assertThat(almostFull.put(1).build().size()).isEqualTo(0x10000);
    }

    @Test
    void builderStaysUsableAfterBuild() {
        RegisterValues.Builder builder = RegisterValues.builder().put(1);
        RegisterValues first = builder.build();
        RegisterValues second = builder.put(2).build();
        assertThat(first).isEqualTo(RegisterValues.of(1));
        assertThat(second).isEqualTo(RegisterValues.of(1, 2));
        assertThat(RegisterValues.builder().build().size()).isZero();
    }

    /** For a 16-bit value, only the byte part of the order applies: BADC and DCBA swap its two bytes. */
    @Test
    void ordersPlaceTheBytesOfA16BitValue() {
        Map<WordOrder, Integer> expected = Map.of(ABCD, 0x1122, CDAB, 0x1122, BADC, 0x2211, DCBA, 0x2211);
        expected.forEach((order, register) -> {
            RegisterValues registers = RegisterValues.of(register);
            assertThat(registers.getUint16(0, order)).isEqualTo(0x1122);
            assertThat(registers.getInt16(0, order)).isEqualTo(0x1122);
            assertThat(RegisterValues.builder().putUint16(0x1122, order).build()).isEqualTo(registers);
            assertThat(RegisterValues.builder().putInt16(0x1122, order).build()).isEqualTo(registers);
        });
    }

    @Test
    void unsigned64BitValuesUseTheWholeRange() {
        java.math.BigInteger max = java.math.BigInteger.TWO.pow(64).subtract(java.math.BigInteger.ONE);
        java.math.BigInteger mixed = new java.math.BigInteger("FEDCBA9876543210", 16);
        Map<WordOrder, RegisterValues> expected = Map.of(
                ABCD, RegisterValues.of(0xFEDC, 0xBA98, 0x7654, 0x3210),
                CDAB, RegisterValues.of(0x3210, 0x7654, 0xBA98, 0xFEDC),
                BADC, RegisterValues.of(0xDCFE, 0x98BA, 0x5476, 0x1032),
                DCBA, RegisterValues.of(0x1032, 0x5476, 0x98BA, 0xDCFE));
        expected.forEach((order, registers) -> {
            assertThat(registers.getUint64(0, order)).isEqualTo(mixed);
            assertThat(RegisterValues.builder().putUint64(mixed, order).build()).isEqualTo(registers);
        });
        assertThat(RegisterValues.of(0xFFFF, 0xFFFF, 0xFFFF, 0xFFFF).getUint64(0, ABCD)).isEqualTo(max);
        assertThat(RegisterValues.builder().putDecimal(new BigDecimal(max, 2), IntegerType.UINT64, ABCD, 2).build()
                .getDecimal(0, IntegerType.UINT64, ABCD, 2)).isEqualTo(new BigDecimal(max, 2));
        assertThatIllegalArgumentException().isThrownBy(
                () -> RegisterValues.builder().putUint64(max.add(java.math.BigInteger.ONE), ABCD));
        assertThatIllegalArgumentException().isThrownBy(
                () -> RegisterValues.builder().putUint64(java.math.BigInteger.ONE.negate(), ABCD));
        assertThatIllegalArgumentException().isThrownBy(
                () -> RegisterValues.builder().putDecimal(new BigDecimal(max), IntegerType.INT64, ABCD, 0));
    }

    @Test
    void theBytesAreThoseOfTheLine() {
        assertThat(RegisterValues.of(0x1234, 0xFF00).toByteArray()).containsExactly(0x12, 0x34, 0xFF, 0x00);
        assertThat(RegisterValues.of().toByteArray()).isEmpty();
    }
}
