package com.monindo.protocol.modbus.points;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import com.monindo.protocol.modbus.RegisterValues;
import com.monindo.protocol.modbus.UnitId;
import com.monindo.protocol.modbus.WordOrder;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class PointTest {

    private static Point of(ValueType type) {
        Point.Builder b = Point.holdingRegister("p", 0).type(type).wordOrder(WordOrder.CDAB);
        if (type == ValueType.STRING) {
            b.length(3);
        }
        return b.build();
    }

    private static PointValue number(String text) {
        return PointValue.of(new BigDecimal(text));
    }

    @Test
    void defaultsAndAccessors() {
        Point p = Point.holdingRegister("p", 7).build();
        assertThat(p.name()).isEqualTo("p");
        assertThat(p.address()).isEqualTo(7);
        assertThat(p.table()).isEqualTo(Table.HOLDING_REGISTER);
        assertThat(p.type()).isEqualTo(ValueType.UINT16);
        assertThat(p.length()).isEqualTo(1);
        assertThat(p.wordOrder()).isEqualTo(WordOrder.ABCD);
        assertThat(p.scale()).isEqualByComparingTo("1");
        assertThat(p.offset()).isEqualByComparingTo("0");
        assertThat(p.unit()).isEmpty();
        assertThat(p.measure()).isEmpty();
        assertThat(p).hasToString("Point[p, hr:7, uint16]");
        assertThat(Point.coil("c", 0).build().type()).isEqualTo(ValueType.BOOL);
        assertThat(Point.discreteInput("d", 0).unit(new UnitId(3)).build().unit()).contains(new UnitId(3));
        assertThat(Point.inputRegister("i", 0).measure("kWh").build().measure()).contains("kWh");
    }

    @Test
    void equalityUsesEveryPart() {
        Point p = Point.holdingRegister("p", 7).build();
        assertThat(p).isEqualTo(Point.holdingRegister("p", 7).build()).hasSameHashCodeAs(
                Point.holdingRegister("p", 7).build());
        assertThat(p).isNotEqualTo("p");
        for (Point other : new Point[] {Point.holdingRegister("q", 7).build(), Point.holdingRegister("p", 8).build(),
            Point.inputRegister("p", 7).build(), Point.holdingRegister("p", 7).unit(new UnitId(1)).build(),
            Point.holdingRegister("p", 7).type(ValueType.INT16).build(),
            Point.holdingRegister("p", 7).wordOrder(WordOrder.BADC).build(),
            Point.holdingRegister("p", 7).scale(BigDecimal.TEN).build(),
            Point.holdingRegister("p", 7).offset(BigDecimal.ONE).build(),
            Point.holdingRegister("p", 7).measure("m").build()}) {
            assertThat(other).isNotEqualTo(p);
        }
        assertThat(Point.holdingRegister("p", 7).type(ValueType.STRING).length(2).build())
                .isNotEqualTo(Point.holdingRegister("p", 7).type(ValueType.STRING).length(3).build());
    }

    @Test
    void refusesPartsThatDoNotAgree() {
        for (String name : new String[] {"", " a", "a ", "a\nb", "x".repeat(65)}) {
            assertThatIllegalArgumentException().isThrownBy(() -> Point.coil(name, 0).build());
        }
        assertThatIllegalArgumentException().isThrownBy(() -> Point.coil("a", 0).type(ValueType.INT16).build());
        assertThatIllegalArgumentException().isThrownBy(() -> Point.coil("a", 0).bit(1).build());
        assertThatIllegalArgumentException().isThrownBy(
                () -> Point.holdingRegister("a", 0).type(ValueType.UINT16).bit(1).build());
        assertThatIllegalArgumentException().isThrownBy(() -> Point.holdingRegister("a", 0).bit(16));
        assertThatIllegalArgumentException().isThrownBy(() -> Point.holdingRegister("a", 0).bit(-1));
        assertThatIllegalArgumentException().isThrownBy(
                () -> Point.holdingRegister("a", 0).type(ValueType.STRING).build());
        assertThatIllegalArgumentException().isThrownBy(() -> Point.holdingRegister("a", 0).length(2).build());
        assertThatIllegalArgumentException().isThrownBy(() -> Point.holdingRegister("a", 0).length(0));
        assertThatIllegalArgumentException().isThrownBy(() -> Point.holdingRegister("a", 0).length(126));
        assertThatIllegalArgumentException().isThrownBy(
                () -> Point.holdingRegister("a", 0).type(ValueType.FLOAT32).build()).withMessageContaining("order");
        assertThatIllegalArgumentException().isThrownBy(() -> Point.holdingRegister("a", -1).build());
        assertThatIllegalArgumentException().isThrownBy(() -> Point.holdingRegister("a", 65536).build());
        assertThatIllegalArgumentException().isThrownBy(
                () -> Point.holdingRegister("a", 65535).type(ValueType.INT32).wordOrder(WordOrder.ABCD).build());
        assertThatIllegalArgumentException().isThrownBy(() -> Point.holdingRegister("a", 0).scale(BigDecimal.ZERO));
        assertThatIllegalArgumentException().isThrownBy(
                () -> Point.holdingRegister("a", 0).scale(new BigDecimal("1E+31")));
        assertThatIllegalArgumentException().isThrownBy(
                () -> Point.holdingRegister("a", 0).offset(new BigDecimal("1".repeat(33))));
        assertThatIllegalArgumentException().isThrownBy(
                () -> Point.coil("a", 0).scale(BigDecimal.TEN).build());
        assertThatIllegalArgumentException().isThrownBy(
                () -> Point.holdingRegister("a", 0).type(ValueType.STRING).length(1).offset(BigDecimal.ONE).build());
        assertThatIllegalArgumentException().isThrownBy(() -> Point.coil("a", 0).measure(""));
        assertThatIllegalArgumentException().isThrownBy(() -> Point.coil("a", 0).measure("m".repeat(65)));
        assertThat(Point.coil("a", 0).measure("m".repeat(64)).build().measure()).isPresent();
        assertThat(Point.holdingRegister("a", 0).scale(new BigDecimal("1E+1")).build().scale()).hasToString("10");
    }

    @Test
    void numbersSurviveTheRoundTrip() {
        for (ValueType type : new ValueType[] {ValueType.INT16, ValueType.INT32, ValueType.INT64, ValueType.FLOAT32,
            ValueType.FLOAT64}) {
            Point p = of(type);
            PointValue value = p.decode(p.encode(PointValue.of(-42)));
            assertThat(((PointValue.Decimal) value).value()).isEqualByComparingTo("-42");
        }
        for (ValueType type : new ValueType[] {ValueType.UINT16, ValueType.UINT32, ValueType.UINT64}) {
            Point p = of(type);
            assertThat(p.decode(p.encode(PointValue.of(42)))).isEqualTo(PointValue.of(42));
            assertThatIllegalArgumentException().isThrownBy(() -> p.encode(PointValue.of(-1)));
        }
    }

    @Test
    void scaleAndOffsetApplyExactly() {
        Point p = Point.holdingRegister("p", 0).scale(new BigDecimal("0.1")).offset(new BigDecimal("-40")).build();
        assertThat(p.decode(RegisterValues.of(615))).isEqualTo(number("21.5"));
        assertThat(p.decode(RegisterValues.of(400))).isEqualTo(number("0"));
        assertThat(p.decode(RegisterValues.of(500))).isEqualTo(number("10"));
        assertThat(p.encode(number("21.5"))).isEqualTo(RegisterValues.of(615));
        assertThatIllegalArgumentException().isThrownBy(() -> p.encode(number("21.55")))
                .withMessageContaining("step");
        assertThatIllegalArgumentException().isThrownBy(() -> p.encode(number("1E+500")));
        assertThatIllegalArgumentException().isThrownBy(() -> p.encode(number("1E-500")));
        assertThatIllegalArgumentException().isThrownBy(() -> p.encode(number("1".repeat(401))));
        assertThatIllegalArgumentException().isThrownBy(() -> p.encode(number("1E+300")));
    }

    @Test
    void floatsKeepValuesThatAreNotFinite() {
        for (ValueType type : new ValueType[] {ValueType.FLOAT32, ValueType.FLOAT64}) {
            Point p = of(type);
            PointValue nan = p.decode(p.encode(new PointValue.NotFinite(Double.NaN)));
            assertThat(((PointValue.NotFinite) nan).value()).isNaN();
            assertThatIllegalArgumentException().isThrownBy(() -> p.encode(number("1E+400")));
        }
        assertThatIllegalArgumentException().isThrownBy(
                () -> of(ValueType.INT16).encode(new PointValue.NotFinite(Double.NaN)));
        assertThatIllegalArgumentException().isThrownBy(() -> new PointValue.NotFinite(1));
    }

    @Test
    void textsAndBits() {
        Point text = of(ValueType.STRING);
        assertThat(text.decode(text.encode(PointValue.of("Pump1")))).isEqualTo(PointValue.of("Pump1"));
        assertThatIllegalArgumentException().isThrownBy(() -> text.encode(PointValue.of("too long")));
        assertThatIllegalArgumentException().isThrownBy(() -> text.encode(PointValue.of(1)));
        assertThatIllegalArgumentException().isThrownBy(() -> of(ValueType.INT16).encode(PointValue.of("1")));
        Point coil = Point.coil("c", 0).build();
        assertThat(coil.decode(true)).isEqualTo(PointValue.of(true));
        assertThatIllegalArgumentException().isThrownBy(() -> coil.encode(PointValue.of(true)));
        assertThatIllegalArgumentException().isThrownBy(() -> coil.decode(RegisterValues.of(1)));
        assertThatIllegalArgumentException().isThrownBy(() -> text.decode(RegisterValues.of(1)));
        assertThatIllegalStateException().isThrownBy(() -> text.decode(true));
    }

    @Test
    void tablesHaveTheLimitsOfOneRequest() {
        assertThat(Table.values()).extracting(Table::maxRead).containsExactly(2000, 2000, 125, 125);
        assertThat(Table.values()).extracting(Table::maxWrite).containsExactly(1968, 0, 0, 123);
        assertThat(Table.values()).extracting(Table::writable).containsExactly(true, false, false, true);
    }

    @Test
    void aBoolCanBeABitOfARegisterOrTheWholeRegister() {
        Point whole = Point.holdingRegister("w", 0).type(ValueType.BOOL).build();
        assertThat(whole.bit()).isEmpty();
        assertThat(whole.decode(RegisterValues.of(0))).isEqualTo(PointValue.of(false));
        assertThat(whole.decode(RegisterValues.of(0x0100))).isEqualTo(PointValue.of(true));
        Point third = Point.inputRegister("b", 0).bit(3).build();
        assertThat(third.type()).isEqualTo(ValueType.BOOL);
        assertThat(third.bit()).hasValue(3);
        assertThat(third).hasToString("Point[b, ir:0, bool, bit 3]").isNotEqualTo(
                Point.inputRegister("b", 0).bit(4).build());
        assertThat(third.decode(RegisterValues.of(0x0008))).isEqualTo(PointValue.of(true));
        assertThat(third.decode(RegisterValues.of(0xFFF7))).isEqualTo(PointValue.of(false));
        // The byte order applies first: bit 3 of the value is bit 3 of the high byte on the line.
        for (WordOrder order : new WordOrder[] {WordOrder.BADC, WordOrder.DCBA}) {
            Point swapped = Point.inputRegister("b", 0).bit(3).wordOrder(order).build();
            assertThat(swapped.decode(RegisterValues.of(0x0800))).isEqualTo(PointValue.of(true));
            assertThat(swapped.decode(RegisterValues.of(0x0008))).isEqualTo(PointValue.of(false));
        }
    }

    private static PointValueException.Reason refusal(Point point, PointValue value) {
        return org.assertj.core.api.Assertions.catchThrowableOfType(PointValueException.class,
                () -> point.encode(value)).reason();
    }

    @Test
    void refusalsAreTyped() {
        Point whole = Point.holdingRegister("p", 0).build();
        assertThat(refusal(whole, PointValue.of("1"))).isEqualTo(PointValueException.Reason.WRONG_KIND);
        assertThat(refusal(whole, PointValue.of(true))).isEqualTo(PointValueException.Reason.WRONG_KIND);
        assertThat(refusal(whole, number("1.5"))).isEqualTo(PointValueException.Reason.NOT_EXACT);
        assertThat(refusal(whole, PointValue.of(65_536))).isEqualTo(PointValueException.Reason.OUT_OF_RANGE);
        assertThat(refusal(whole, number("1E+500"))).isEqualTo(PointValueException.Reason.OUT_OF_RANGE);
        assertThat(refusal(of(ValueType.FLOAT32), number("1E+300")))
                .isEqualTo(PointValueException.Reason.OUT_OF_RANGE);
        assertThat(refusal(of(ValueType.STRING), PointValue.of("seven c")))
                .isEqualTo(PointValueException.Reason.TEXT_TOO_LONG);
        assertThat(refusal(of(ValueType.STRING), PointValue.of("\u20ac")))
                .isEqualTo(PointValueException.Reason.TEXT_NOT_ENCODABLE);
        assertThat(refusal(Point.holdingRegister("p", 0).bit(1).build(), PointValue.of(true)))
                .isEqualTo(PointValueException.Reason.NOT_WRITABLE);
        assertThat(new PointValueException(PointValueException.Reason.NOT_WRITABLE, "m")).hasMessage("m");
    }

    private static double float64(Point point, String text) {
        return point.encode(number(text)).getDouble(0, WordOrder.CDAB);
    }

    private static float float32(Point point, String text) {
        return point.encode(number(text)).getFloat(0, WordOrder.CDAB);
    }

    @Test
    void aFloat64TakesTheNearestNumber() {
        Point wide = of(ValueType.FLOAT64);
        assertThat(float64(wide, "0.30000000000000004")).isEqualTo(0.30000000000000004);
        assertThat(float64(wide, "1.7976931348623157E308")).isEqualTo(Double.MAX_VALUE);
        assertThat(float64(wide, "-1.7976931348623157E308")).isEqualTo(-Double.MAX_VALUE);
        assertThat(float64(wide, "12345678901234567890")).isEqualTo(1.2345678901234567E19);
        assertThat(float64(wide, "4.9E-324")).isEqualTo(Double.MIN_VALUE);
        assertThat(float64(wide, "2.225073858507201E-308")).isEqualTo(2.225073858507201E-308);
    }

    @Test
    void aFloat32TakesTheNearestNumber() {
        Point narrow = of(ValueType.FLOAT32);
        // Halfway between 1 and the next float: the tie goes to the even number. Just above it, the next float.
        assertThat(float32(narrow, "1.000000059604644775390625")).isEqualTo(1.0f);
        assertThat(float32(narrow, "1.000000059604644775380625")).isEqualTo(1.0f);
        assertThat(float32(narrow, "1.000000059604644775400625")).isEqualTo(1.0000001f);
        assertThat(float32(narrow, "1.4E-45")).isEqualTo(Float.MIN_VALUE);
        assertThat(float32(narrow, "-3.4028235E38")).isEqualTo(-Float.MAX_VALUE);
    }

    @Test
    void aScaleOfOneAndAnOffsetAreExactForAFloat() {
        Point p = Point.holdingRegister("p", 0).type(ValueType.FLOAT64).wordOrder(WordOrder.CDAB)
                .scale(new BigDecimal("1.00")).offset(new BigDecimal("1000")).build();
        assertThat(float64(p, "1000.30000000000000001")).isEqualTo(0.3);
        assertThat(float64(p, "1000.300000000000000044")).isEqualTo(0.30000000000000004);
    }

    @Test
    void aNegativeScaleRoundsAFloatOnce() {
        Point p = Point.holdingRegister("p", 0).type(ValueType.FLOAT64).wordOrder(WordOrder.CDAB)
                .scale(new BigDecimal("-0.1")).build();
        assertThat(float64(p, "-0.030000000000000004")).isEqualTo(0.30000000000000004);
        assertThat(float64(p, "1.7976931348623157E307")).isEqualTo(-Double.MAX_VALUE);
    }

    @Test
    void aFloatTypeRefusesOnlyWhatDoesNotRoundToAFiniteNumber() {
        Point wide = of(ValueType.FLOAT64);
        assertThat(float64(wide, "1.7976931348623158E308")).isEqualTo(Double.MAX_VALUE);
        assertThat(refusal(wide, number("1.7976931348623159E308")))
                .isEqualTo(PointValueException.Reason.OUT_OF_RANGE);
        Point narrow = of(ValueType.FLOAT32);
        assertThat(float32(narrow, "3.40282356E38")).isEqualTo(Float.MAX_VALUE);
        assertThat(refusal(narrow, number("-3.4028236E38"))).isEqualTo(PointValueException.Reason.OUT_OF_RANGE);
    }

    /** The exact decimal of a very small double has more decimals than a point accepts; the short one does not. */
    @Test
    void aValueHasALimitOfDecimals() {
        Point p = of(ValueType.FLOAT64);
        assertThat(float64(p, "1E-400")).isZero();
        assertThat(refusal(p, number("1E-401"))).isEqualTo(PointValueException.Reason.OUT_OF_RANGE);
        assertThat(refusal(p, PointValue.of(new BigDecimal(1E-200)))).isEqualTo(PointValueException.Reason.OUT_OF_RANGE);
        assertThat(p.encode(PointValue.of(BigDecimal.valueOf(1E-200))).getDouble(0, WordOrder.CDAB)).isEqualTo(1E-200);
    }
}
