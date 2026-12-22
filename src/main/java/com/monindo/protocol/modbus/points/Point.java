package com.monindo.protocol.modbus.points;

import com.monindo.protocol.modbus.RegisterValues;
import com.monindo.protocol.modbus.UnitId;
import com.monindo.protocol.modbus.WordOrder;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.Optional;

/**
 * One named value of a device: where it is, and how to read it. Instances are immutable and thread-safe.
 *
 * {@snippet class=JavadocSnippetsTest region=build-points}
 *
 * <h2 id="values">Values</h2>
 * The value of a numeric point is {@code raw * scale + offset}. Integer types are exact. A text uses the ISO-8859-1
 * character set and ends at the first zero byte.
 *
 * <p>Two points are equal if all their parts are equal.
 */
@Immutable
public final class Point {

    private static final int MAX_NAME = 64;
    private static final int MAX_MEASURE = 64;
    private static final int MAX_DIGITS = 32;
    private static final int MAX_SCALE = 30;
    private static final int MAX_EXPONENT = 400;

    private final String name;
    private final UnitId unit;
    private final Table table;
    private final int address;
    private final ValueType type;
    private final int length;
    private final WordOrder order;
    private final BigDecimal scale;
    private final BigDecimal offset;
    private final String measure;

    private Point(Builder b, ValueType type, int length, WordOrder order) {
        this.name = b.name;
        this.unit = b.unit;
        this.table = b.table;
        this.address = b.address;
        this.type = type;
        this.length = length;
        this.order = order;
        this.scale = b.scale;
        this.offset = b.offset;
        this.measure = b.measure;
    }

    /**
     * Starts a coil. Its type is {@link ValueType#BOOL}.
     *
     * @param name    1 to 64 characters, no control character, no space at the start or the end
     * @param address the zero-based address, 0 to 65535
     * @return a new builder
     */
    public static Builder coil(String name, int address) {
        return new Builder(name, Table.COIL, address);
    }

    /**
     * Starts a discrete input. Its type is {@link ValueType#BOOL}.
     *
     * @param name    1 to 64 characters, as for {@link #coil coil}
     * @param address the zero-based address, 0 to 65535
     * @return a new builder
     */
    public static Builder discreteInput(String name, int address) {
        return new Builder(name, Table.DISCRETE_INPUT, address);
    }

    /**
     * Starts an input register. Its type is {@link ValueType#UINT16} until you give another.
     *
     * @param name    1 to 64 characters, as for {@link #coil coil}
     * @param address the zero-based address of the first register, 0 to 65535
     * @return a new builder
     */
    public static Builder inputRegister(String name, int address) {
        return new Builder(name, Table.INPUT_REGISTER, address);
    }

    /**
     * Starts a holding register. Its type is {@link ValueType#UINT16} until you give another.
     *
     * @param name    1 to 64 characters, as for {@link #coil coil}
     * @param address the zero-based address of the first register, 0 to 65535
     * @return a new builder
     */
    public static Builder holdingRegister(String name, int address) {
        return new Builder(name, Table.HOLDING_REGISTER, address);
    }

    /**
     * Gives the name.
     *
     * @return the name
     */
    public String name() {
        return name;
    }

    /**
     * Gives the unit id of the point, if it names one.
     *
     * @return the unit id, or empty when the caller chooses it
     */
    public Optional<UnitId> unit() {
        return Optional.ofNullable(unit);
    }

    /**
     * Gives the table.
     *
     * @return the table
     */
    public Table table() {
        return table;
    }

    /**
     * Gives the address of the first item.
     *
     * @return 0 to 65535
     */
    public int address() {
        return address;
    }

    /**
     * Gives the value type.
     *
     * @return the type
     */
    public ValueType type() {
        return type;
    }

    /**
     * Gives the number of registers or bits of the value.
     *
     * @return 1 to 125
     */
    public int length() {
        return length;
    }

    /**
     * Gives the word and byte order.
     *
     * @return the order; {@link WordOrder#ABCD} for a point of one item that did not give one
     */
    public WordOrder wordOrder() {
        return order;
    }

    /**
     * Gives the factor of the raw value.
     *
     * @return the scale, never 0
     */
    public BigDecimal scale() {
        return scale;
    }

    /**
     * Gives the number that is added after the scale.
     *
     * @return the offset
     */
    public BigDecimal offset() {
        return offset;
    }

    /**
     * Gives the unit of measure, for people, for example {@code kWh}.
     *
     * @return the unit of measure, or empty
     */
    public Optional<String> measure() {
        return Optional.ofNullable(measure);
    }

    /**
     * Gives the value of the registers of a register point.
     *
     * @param registers exactly {@link #length()} registers, the first at {@link #address()}
     * @return a {@link PointValue.Decimal}, {@link PointValue.NotFinite} or {@link PointValue.Text}
     * @throws IllegalArgumentException if the point is a bit, or the number of registers is not the length
     */
    public PointValue decode(RegisterValues registers) {
        if (registers.size() != length || table.bits()) {
            throw new IllegalArgumentException(table.bits() ? "a bit point has no registers"
                    : "the point needs " + length + " registers, not " + registers.size());
        }
        return switch (type) {
            case BOOL -> throw new IllegalStateException("a register point is not a bool");
            case INT16 -> number(BigDecimal.valueOf(registers.getInt16(0, order)));
            case UINT16 -> number(BigDecimal.valueOf(registers.getUint16(0, order)));
            case INT32 -> number(BigDecimal.valueOf(registers.getInt32(0, order)));
            case UINT32 -> number(BigDecimal.valueOf(registers.getUint32(0, order)));
            case INT64 -> number(BigDecimal.valueOf(registers.getInt64(0, order)));
            case FLOAT32 -> {
                float f = registers.getFloat(0, order);
                yield Float.isFinite(f) ? number(new BigDecimal(Float.toString(f))) : new PointValue.NotFinite(f);
            }
            case FLOAT64 -> {
                double d = registers.getDouble(0, order);
                yield Double.isFinite(d) ? number(BigDecimal.valueOf(d)) : new PointValue.NotFinite(d);
            }
            case STRING -> new PointValue.Text(
                    registers.getString(0, length, order, StandardCharsets.ISO_8859_1));
        };
    }

    /**
     * Gives the value of a bit point.
     *
     * @param bit the bit at {@link #address()}
     * @return a {@link PointValue.Bit}
     * @throws IllegalStateException if the point is not a coil or a discrete input
     */
    public PointValue decode(boolean bit) {
        if (!table.bits()) {
            throw new IllegalStateException("a register point has no bit");
        }
        return new PointValue.Bit(bit);
    }

    /**
     * Gives the registers of a value, for a write. An integer type accepts only a value that it can hold exactly: the
     * method does not round. A float type takes the nearest number that it can hold. A bit point has no registers:
     * write the value of its {@link PointValue.Bit} to the coil.
     *
     * @param value the value in the units of the point
     * @return {@link #length()} registers
     * @throws IllegalArgumentException if the point is a bit, the kind of value does not fit the type, or the type
     *                                  cannot hold the value
     */
    public RegisterValues encode(PointValue value) {
        Objects.requireNonNull(value, "value");
        if (table.bits()) {
            throw new IllegalArgumentException("a bit point has no registers");
        }
        RegisterValues.Builder b = RegisterValues.builder();
        if (type == ValueType.STRING && value instanceof PointValue.Text text) {
            return b.putString(text.value(), length, order, StandardCharsets.ISO_8859_1).build();
        }
        if (value instanceof PointValue.NotFinite n && type == ValueType.FLOAT32) {
            return b.putFloat((float) n.value(), order).build();
        }
        if (value instanceof PointValue.NotFinite n && type == ValueType.FLOAT64) {
            return b.putDouble(n.value(), order).build();
        }
        if (type == ValueType.STRING || !(value instanceof PointValue.Decimal decimal)) {
            throw new IllegalArgumentException("a " + type.label() + " does not take this kind of value");
        }
        BigDecimal given = decimal.value();
        if (Math.abs((long) given.scale()) > MAX_EXPONENT || given.precision() > MAX_EXPONENT) {
            throw new IllegalArgumentException("the value is out of range");
        }
        BigDecimal raw = given.subtract(offset);
        if (type == ValueType.FLOAT32) {
            float f = raw.divide(scale, MathContext.DECIMAL64).floatValue();
            if (!Float.isFinite(f)) {
                throw new IllegalArgumentException("the value does not fit a float32");
            }
            return b.putFloat(f, order).build();
        }
        if (type == ValueType.FLOAT64) {
            double d = raw.divide(scale, MathContext.DECIMAL64).doubleValue();
            if (!Double.isFinite(d)) {
                throw new IllegalArgumentException("the value does not fit a float64");
            }
            return b.putDouble(d, order).build();
        }
        BigDecimal whole;
        try {
            whole = raw.divide(scale, 0, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException e) {
            throw new IllegalArgumentException("the point cannot hold " + given
                    + " exactly: its step is " + scale.abs().toPlainString(), e);
        }
        return b.putDecimal(whole, type.integer().orElseThrow(), order, 0).build();
    }

    private PointValue number(BigDecimal raw) {
        if (!scaled(scale, offset)) {
            return new PointValue.Decimal(raw);
        }
        BigDecimal v = raw.multiply(scale).add(offset).stripTrailingZeros();
        return new PointValue.Decimal(v.scale() < 0 ? v.setScale(0) : v);
    }

    private static boolean scaled(BigDecimal scale, BigDecimal offset) {
        return scale.compareTo(BigDecimal.ONE) != 0 || offset.signum() != 0;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Point p && name.equals(p.name) && Objects.equals(unit, p.unit) && table == p.table
                && address == p.address && type == p.type && length == p.length && order == p.order
                && scale.equals(p.scale) && offset.equals(p.offset) && Objects.equals(measure, p.measure);
    }

    @Override
    public int hashCode() {
        return Objects.hash(name, unit, table, address, type, length, order, scale, offset, measure);
    }

    @Override
    public String toString() {
        return "Point[" + name + ", " + table.label() + ":" + address + ", " + type.label() + "]";
    }

    /**
     * Collects the parts of a point. Each method returns this builder; {@link #build()} checks the parts together. A
     * builder is not thread-safe.
     */
    public static final class Builder {

        private final String name;
        private final Table table;
        private final int address;
        private UnitId unit;
        private ValueType type;
        private int length;
        private WordOrder order;
        private BigDecimal scale = BigDecimal.ONE;
        private BigDecimal offset = BigDecimal.ZERO;
        private String measure;

        private Builder(String name, Table table, int address) {
            this.name = Objects.requireNonNull(name, "name");
            this.table = table;
            this.address = address;
        }

        /**
         * Sets the unit id. Without it, the caller chooses the unit.
         *
         * @param unit the unit id
         * @return this builder
         */
        public Builder unit(UnitId unit) {
            this.unit = Objects.requireNonNull(unit, "unit");
            return this;
        }

        /**
         * Sets the value type. The default is {@code BOOL} for a bit and {@code UINT16} for a register.
         *
         * @param type the type
         * @return this builder
         */
        public Builder type(ValueType type) {
            this.type = Objects.requireNonNull(type, "type");
            return this;
        }

        /**
         * Sets the number of registers of a text. Only a {@link ValueType#STRING} needs it.
         *
         * @param registers 1 to 125
         * @return this builder
         */
        public Builder length(int registers) {
            if (registers < 1 || registers > Table.HOLDING_REGISTER.maxRead()) {
                throw new IllegalArgumentException("length out of range 1-125: " + registers);
            }
            this.length = registers;
            return this;
        }

        /**
         * Sets the word and byte order. A number in 2 or 4 registers must have one, because devices differ.
         *
         * @param order the order of the device
         * @return this builder
         */
        public Builder wordOrder(WordOrder order) {
            this.order = Objects.requireNonNull(order, "order");
            return this;
        }

        /**
         * Sets the factor of the raw value. The default is 1.
         *
         * @param scale not 0, at most 32 digits and a decimal exponent from -30 to 30
         * @return this builder
         */
        public Builder scale(BigDecimal scale) {
            this.scale = bounded(scale, "scale");
            if (scale.signum() == 0) {
                throw new IllegalArgumentException("the scale must not be 0");
            }
            return this;
        }

        /**
         * Sets the number that is added after the scale. The default is 0.
         *
         * @param offset at most 32 digits and a decimal exponent from -30 to 30
         * @return this builder
         */
        public Builder offset(BigDecimal offset) {
            this.offset = bounded(offset, "offset");
            return this;
        }

        /**
         * Sets the unit of measure, for people.
         *
         * @param measure 1 to 64 characters, no control character, no space at the start or the end
         * @return this builder
         */
        public Builder measure(String measure) {
            this.measure = text(measure, MAX_MEASURE, "unit of measure");
            return this;
        }

        /**
         * Makes the point.
         *
         * @return the point
         * @throws IllegalArgumentException if the name is not valid, the address range leaves 0 to 65535, the type
         *                                  does not fit the table, a text has no length, the length does not fit
         *                                  the type, a number of several registers has no word order, or a bit or a
         *                                  text has a scale or an offset
         */
        public Point build() {
            text(name, MAX_NAME, "name");
            ValueType t = type != null ? type : table.bits() ? ValueType.BOOL : ValueType.UINT16;
            if (table.bits() != (t == ValueType.BOOL)) {
                throw new IllegalArgumentException("a " + table.label() + (table.bits() ? " is a bool"
                        : " is not a bool: give a register type"));
            }
            int n = length != 0 ? length : t.registers();
            if (n == 0) {
                throw new IllegalArgumentException("a string needs a length in registers");
            }
            if (t.registers() != 0 && n != t.registers()) {
                throw new IllegalArgumentException("a " + t.label() + " has " + t.registers() + " registers");
            }
            if (address < 0 || address + n > 0x10000) {
                throw new IllegalArgumentException("the point ends after address 65535");
            }
            if (order == null && t.registers() > 1) {
                throw new IllegalArgumentException("a " + t.label() + " needs a word order");
            }
            if (scaled(scale, offset) && (t == ValueType.BOOL || t == ValueType.STRING)) {
                throw new IllegalArgumentException("a " + t.label() + " has no scale or offset");
            }
            return new Point(this, t, n, order != null ? order : WordOrder.ABCD);
        }

        private static BigDecimal bounded(BigDecimal value, String what) {
            Objects.requireNonNull(value, what);
            // A negative scale such as 1E+1 becomes 10, so that a map file gives the same number again.
            if (Math.abs((long) value.scale()) <= MAX_SCALE) {
                BigDecimal plain = value.scale() < 0 ? value.setScale(0) : value;
                if (plain.precision() <= MAX_DIGITS) {
                    return plain;
                }
            }
            throw new IllegalArgumentException("the " + what + " is out of range");
        }

        private static String text(String value, int max, String what) {
            Objects.requireNonNull(value, what);
            if (value.isEmpty() || value.length() > max || !value.equals(value.strip())
                    || value.chars().anyMatch(Character::isISOControl)) {
                throw new IllegalArgumentException("the " + what + " needs 1 to " + max
                        + " characters, no control character and no space at the start or the end");
            }
            return value;
        }
    }
}
