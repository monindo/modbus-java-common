package com.monindo.protocol.modbus.points;

import static org.assertj.core.api.Assertions.assertThat;

import com.monindo.protocol.modbus.RegisterValues;
import com.monindo.protocol.modbus.WordOrder;
import java.math.BigDecimal;
import java.math.MathContext;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.RandomDistribution;

/** A float point writes the number that is nearest to the value, for random bit patterns of each finite number. */
class PointFloatProperties {

    private static final String SEED = "20261224";
    private static final int TRIES = 20_000;
    /** The largest number of decimals of a value that a point accepts. */
    private static final int MAX_DECIMALS = 400;
    /** Many more digits than a quotient of the library has. */
    private static final MathContext REFERENCE = new MathContext(100);

    /** Finite doubles, without negative zero: a decimal has no sign for zero. */
    @Provide
    Arbitrary<Double> doubles() {
        Arbitrary<Double> random = Arbitraries.longs().withDistribution(RandomDistribution.uniform())
                .map(Double::longBitsToDouble);
        Arbitrary<Double> powers = Combinators.combine(Arbitraries.integers().between(-1074, 1023),
                Arbitraries.of(-1, 0, 1)).as((exponent, step) -> {
                    double power = Math.scalb(1.0, exponent);
                    return step < 0 ? Math.nextDown(power) : step > 0 ? Math.nextUp(power) : power;
                });
        Arbitrary<Double> subnormal = Arbitraries.longs().withDistribution(RandomDistribution.uniform())
                .map(bits -> Double.longBitsToDouble(bits & 0x800F_FFFF_FFFF_FFFFL));
        Arbitrary<Double> edges = Arbitraries.of(0.0, Double.MIN_VALUE, -Double.MIN_VALUE, Double.MIN_NORMAL,
                Double.MAX_VALUE, -Double.MAX_VALUE, 0.1 + 0.2);
        return Arbitraries.oneOf(random, powers, subnormal, edges)
                .filter(d -> Double.isFinite(d) && Double.doubleToRawLongBits(d) != Long.MIN_VALUE);
    }

    /** Finite floats, without negative zero. */
    @Provide
    Arbitrary<Float> floats() {
        Arbitrary<Float> random = Arbitraries.integers().withDistribution(RandomDistribution.uniform())
                .map(Float::intBitsToFloat);
        Arbitrary<Float> powers = Combinators.combine(Arbitraries.integers().between(-149, 127),
                Arbitraries.of(-1, 0, 1)).as((exponent, step) -> {
                    float power = Math.scalb(1.0f, exponent);
                    return step < 0 ? Math.nextDown(power) : step > 0 ? Math.nextUp(power) : power;
                });
        Arbitrary<Float> subnormal = Arbitraries.integers().withDistribution(RandomDistribution.uniform())
                .map(bits -> Float.intBitsToFloat(bits & 0x807F_FFFF));
        Arbitrary<Float> edges = Arbitraries.of(0.0f, Float.MIN_VALUE, -Float.MIN_VALUE, Float.MIN_NORMAL,
                Float.MAX_VALUE, -Float.MAX_VALUE);
        return Arbitraries.oneOf(random, powers, subnormal, edges)
                .filter(f -> Float.isFinite(f) && Float.floatToRawIntBits(f) != Integer.MIN_VALUE);
    }

    /** Values with up to 60 digits and an exponent that fits a float for the scales below. */
    @Provide
    Arbitrary<BigDecimal> values() {
        return Combinators.combine(Arbitraries.strings().numeric().ofMinLength(1).ofMaxLength(60),
                Arbitraries.integers().between(-80, 20), Arbitraries.of(true, false))
                .as((digits, exponent, negative) -> {
                    BigDecimal v = new BigDecimal(digits + "E" + (exponent - digits.length()));
                    return negative ? v.negate() : v;
                });
    }

    @Provide
    Arbitrary<BigDecimal> scales() {
        return Arbitraries.of("0.1", "3", "-7", "1.8", "-0.003", "86400", "1E-10").map(BigDecimal::new);
    }

    @Provide
    Arbitrary<BigDecimal> offsets() {
        return Arbitraries.of("0", "-40", "0.1", "273.15").map(BigDecimal::new);
    }

    private static Point point(ValueType type, BigDecimal scale, BigDecimal offset) {
        return Point.holdingRegister("p", 0).type(type).wordOrder(WordOrder.CDAB).scale(scale).offset(offset).build();
    }

    private static Point point(ValueType type) {
        return point(type, BigDecimal.ONE, BigDecimal.ZERO);
    }

    private static RegisterValues registers(double d) {
        return RegisterValues.builder().putDouble(d, WordOrder.CDAB).build();
    }

    private static RegisterValues registers(float f) {
        return RegisterValues.builder().putFloat(f, WordOrder.CDAB).build();
    }

    @Property(seed = SEED, tries = TRIES)
    void aDoubleThatWasReadIsWrittenBackUnchanged(@ForAll("doubles") double d) {
        Point p = point(ValueType.FLOAT64);
        assertThat(p.encode(p.decode(registers(d)))).isEqualTo(registers(d));
    }

    @Property(seed = SEED, tries = TRIES)
    void aFloatThatWasReadIsWrittenBackUnchanged(@ForAll("floats") float f) {
        Point p = point(ValueType.FLOAT32);
        assertThat(p.encode(p.decode(registers(f)))).isEqualTo(registers(f));
    }

    @Property(seed = SEED, tries = TRIES)
    void theShortAndTheExactDecimalGiveTheSameDouble(@ForAll("doubles") double d) {
        Point p = point(ValueType.FLOAT64);
        assertThat(p.encode(PointValue.of(BigDecimal.valueOf(d)))).isEqualTo(registers(d));
        BigDecimal exact = new BigDecimal(d);
        // PointTest.aValueHasALimitOfDecimals covers the others.
        if (exact.scale() <= MAX_DECIMALS) {
            assertThat(p.encode(PointValue.of(exact))).isEqualTo(registers(d));
        }
    }

    @Property(seed = SEED, tries = TRIES)
    void theShortAndTheExactDecimalGiveTheSameFloat(@ForAll("floats") float f) {
        Point p = point(ValueType.FLOAT32);
        assertThat(p.encode(PointValue.of(new BigDecimal(Float.toString(f))))).isEqualTo(registers(f));
        assertThat(p.encode(PointValue.of(new BigDecimal(f)))).isEqualTo(registers(f));
    }

    @Property(seed = SEED, tries = TRIES)
    void aScaleAndAnOffsetGiveTheNearestNumber(@ForAll("values") BigDecimal value, @ForAll("scales") BigDecimal scale,
            @ForAll("offsets") BigDecimal offset) {
        BigDecimal reference = value.subtract(offset).divide(scale, REFERENCE);
        assertThat(point(ValueType.FLOAT64, scale, offset).encode(PointValue.of(value)))
                .isEqualTo(registers(reference.doubleValue()));
        assertThat(point(ValueType.FLOAT32, scale, offset).encode(PointValue.of(value)))
                .isEqualTo(registers(reference.floatValue()));
    }
}
