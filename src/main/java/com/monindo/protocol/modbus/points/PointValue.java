package com.monindo.protocol.modbus.points;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * The value of a point, in the units of the point: a bit, a number or a text. A {@code switch} over the four records
 * is complete. Instances are immutable.
 */
public sealed interface PointValue {

    /**
     * Gives a bit value.
     *
     * @param value the bit
     * @return the value
     */
    static PointValue of(boolean value) {
        return new Bit(value);
    }

    /**
     * Gives a number.
     *
     * @param value the number
     * @return the value
     */
    static PointValue of(BigDecimal value) {
        return new Decimal(value);
    }

    /**
     * Gives a whole number.
     *
     * @param value the number
     * @return the value
     */
    static PointValue of(long value) {
        return new Decimal(BigDecimal.valueOf(value));
    }

    /**
     * Gives a text.
     *
     * @param value the text
     * @return the value
     */
    static PointValue of(String value) {
        return new Text(value);
    }

    /**
     * The value of a {@link ValueType#BOOL}.
     *
     * @param value the bit
     */
    record Bit(boolean value) implements PointValue {
    }

    /**
     * A number. Two numbers are equal as {@link BigDecimal#equals} says: 1.0 is not equal to 1.
     *
     * @param value the number
     */
    record Decimal(BigDecimal value) implements PointValue {

        /** Checks that there is a number. */
        public Decimal {
            Objects.requireNonNull(value, "value");
        }
    }

    /**
     * A floating point value that is not a finite number. Many devices use NaN for "no value". The scale and the offset
     * of the point do not apply to it.
     *
     * @param value NaN or an infinity
     */
    record NotFinite(double value) implements PointValue {

        /**
         * Checks that the value is not finite.
         *
         * @throws IllegalArgumentException if the value is finite
         */
        public NotFinite {
            if (Double.isFinite(value)) {
                throw new IllegalArgumentException("a finite number is a Decimal");
            }
        }
    }

    /**
     * A text.
     *
     * @param value the text
     */
    record Text(String value) implements PointValue {

        /** Checks that there is a text. */
        public Text {
            Objects.requireNonNull(value, "value");
        }
    }
}
