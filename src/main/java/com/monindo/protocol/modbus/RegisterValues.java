package com.monindo.protocol.modbus;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.util.Arrays;
import java.util.Objects;

/**
 * An immutable sequence of 16-bit registers, each 0 to 65535: the content of holding registers or of input
 * registers.
 *
 * <p>A register holds 16 bits. A device puts a wider value, a float or a text in several registers. The typed getters
 * read these values, and a {@link Builder} writes them. The index of a getter is a position in this sequence, not a
 * Modbus address: index 0 is the first register of the read. Each typed getter and each builder method takes the
 * {@link WordOrder} of the device.
 *
 * {@snippet class=JavadocSnippetsTest region=read-typed-values}
 *
 * <p>To write typed values, collect them with a builder, then write the registers:
 * {@snippet class=JavadocSnippetsTest region=write-typed-values}
 *
 * <table class="striped">
 *   <caption>Typed getters</caption>
 *   <thead>
 *     <tr><th scope="col">Device value</th><th scope="col">Registers</th><th scope="col">Getter</th>
 *         <th scope="col">Builder method</th></tr>
 *   </thead>
 *   <tbody>
 *     <tr><th scope="row">signed 16-bit</th><td>1</td><td>{@link #getInt16 getInt16}</td>
 *         <td>{@link Builder#putInt16 putInt16}</td></tr>
 *     <tr><th scope="row">unsigned 16-bit</th><td>1</td><td>{@link #getUint16 getUint16}</td>
 *         <td>{@link Builder#putUint16 putUint16}</td></tr>
 *     <tr><th scope="row">signed 32-bit</th><td>2</td><td>{@link #getInt32 getInt32}</td>
 *         <td>{@link Builder#putInt32 putInt32}</td></tr>
 *     <tr><th scope="row">unsigned 32-bit</th><td>2</td><td>{@link #getUint32 getUint32}</td>
 *         <td>{@link Builder#putUint32 putUint32}</td></tr>
 *     <tr><th scope="row">signed 64-bit</th><td>4</td><td>{@link #getInt64 getInt64}</td>
 *         <td>{@link Builder#putInt64 putInt64}</td></tr>
 *     <tr><th scope="row">unsigned 64-bit</th><td>4</td><td>{@link #getUint64 getUint64}</td>
 *         <td>{@link Builder#putUint64 putUint64}</td></tr>
 *     <tr><th scope="row">IEEE 754 float</th><td>2</td><td>{@link #getFloat getFloat}</td>
 *         <td>{@link Builder#putFloat putFloat}</td></tr>
 *     <tr><th scope="row">IEEE 754 double</th><td>4</td><td>{@link #getDouble getDouble}</td>
 *         <td>{@link Builder#putDouble putDouble}</td></tr>
 *     <tr><th scope="row">integer with decimals</th><td>1, 2 or 4</td><td>{@link #getDecimal getDecimal}</td>
 *         <td>{@link Builder#putDecimal putDecimal}</td></tr>
 *     <tr><th scope="row">text</th><td>any</td><td>{@link #getString getString}</td>
 *         <td>{@link Builder#putString putString}</td></tr>
 *   </tbody>
 * </table>
 *
 * <p>Two sequences are equal if they hold the same registers in the same order.
 */
public final class RegisterValues {

    private static final int MAX_BUILDER_REGISTERS = 0x10000;
    private static final int MIN_DECIMALS = -10;
    private static final int MAX_DECIMALS = 10;
    /** The digits of the largest unsigned 64-bit value. */
    private static final int MAX_INTEGER_DIGITS = 20;

    private final int[] values;

    private RegisterValues(int[] values) {
        this.values = values;
    }

    /**
     * Creates a sequence from register values, as they go on the line.
     *
     * @param source the values, each 0 to 65535; the method copies the array
     * @return the sequence, which can be empty
     * @throws IllegalArgumentException if a value is out of range
     */
    public static RegisterValues of(int... source) {
        int[] copy = source.clone();
        for (int v : copy) {
            requireRegister(v);
        }
        return new RegisterValues(copy);
    }

    /**
     * Starts a sequence of typed values, for a write.
     *
     * @return a new, empty builder
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Gives the number of registers.
     *
     * @return the size, 0 or more
     */
    public int size() {
        return values.length;
    }

    /**
     * Gives one register as received, with no change of byte order.
     *
     * @param index the position, 0 to {@code size() - 1}
     * @return the value, 0 to 65535
     * @throws IndexOutOfBoundsException if the index is not in this sequence
     */
    public int get(int index) {
        return values[index];
    }

    /**
     * Reads a signed 16-bit value from one register. Only the byte part of the order applies.
     *
     * @param index the position
     * @param order the order of the device
     * @return -32768 to 32767
     * @throws IndexOutOfBoundsException if the register is not in this sequence
     */
    public int getInt16(int index, WordOrder order) {
        return (short) bits(index, 1, order);
    }

    /**
     * Reads an unsigned 16-bit value from one register. Only the byte part of the order applies.
     *
     * @param index the position
     * @param order the order of the device
     * @return 0 to 65535
     * @throws IndexOutOfBoundsException if the register is not in this sequence
     */
    public int getUint16(int index, WordOrder order) {
        return (int) bits(index, 1, order);
    }

    /**
     * Reads a signed 32-bit value from two registers.
     *
     * @param index the first register
     * @param order the order of the device
     * @return the value
     * @throws IndexOutOfBoundsException if a register is not in this sequence
     */
    public int getInt32(int index, WordOrder order) {
        return (int) bits(index, 2, order);
    }

    /**
     * Reads an unsigned 32-bit value from two registers.
     *
     * @param index the first register
     * @param order the order of the device
     * @return 0 to 4294967295
     * @throws IndexOutOfBoundsException if a register is not in this sequence
     */
    public long getUint32(int index, WordOrder order) {
        return bits(index, 2, order);
    }

    /**
     * Reads a signed 64-bit value from four registers.
     *
     * @param index the first register
     * @param order the order of the device
     * @return the value
     * @throws IndexOutOfBoundsException if a register is not in this sequence
     */
    public long getInt64(int index, WordOrder order) {
        return bits(index, 4, order);
    }

    /**
     * Reads an unsigned 64-bit value from four registers.
     *
     * @param index the first register
     * @param order the order of the device
     * @return 0 to 18446744073709551615
     * @throws IndexOutOfBoundsException if a register is not in this sequence
     */
    public BigInteger getUint64(int index, WordOrder order) {
        return IntegerType.UINT64.value(bits(index, 4, order));
    }

    /**
     * Reads an IEEE 754 single-precision value from two registers.
     *
     * @param index the first register
     * @param order the order of the device
     * @return the value
     * @throws IndexOutOfBoundsException if a register is not in this sequence
     */
    public float getFloat(int index, WordOrder order) {
        return Float.intBitsToFloat(getInt32(index, order));
    }

    /**
     * Reads an IEEE 754 double-precision value from four registers.
     *
     * @param index the first register
     * @param order the order of the device
     * @return the value
     * @throws IndexOutOfBoundsException if a register is not in this sequence
     */
    public double getDouble(int index, WordOrder order) {
        return Double.longBitsToDouble(getInt64(index, order));
    }

    /**
     * Reads an integer and moves its decimal point, with no rounding. With 1 decimal, the raw value 2345 gives 234.5.
     * With -2 decimals, it gives 234500.
     *
     * @param index    the first register
     * @param type     the integer that the device stores
     * @param order    the order of the device
     * @param decimals the number of decimals, -10 to 10
     * @return the exact value
     * @throws IllegalArgumentException  if the number of decimals is out of range
     * @throws IndexOutOfBoundsException if a register is not in this sequence
     */
    public BigDecimal getDecimal(int index, IntegerType type, WordOrder order, int decimals) {
        Objects.requireNonNull(type, "type");
        requireDecimals(decimals);
        return new BigDecimal(type.value(bits(index, type.registers(), order)), decimals);
    }

    /**
     * Reads text. The bytes come in address order; only the byte part of the order applies. The first zero byte ends
     * the text. Bytes that are not valid in the character set become U+FFFD.
     *
     * @param index   the first register
     * @param count   the number of registers
     * @param order   the order of the device
     * @param charset the character set of the device, for example US-ASCII or ISO-8859-1
     * @return the text
     * @throws IndexOutOfBoundsException if a register is not in this sequence
     */
    public String getString(int index, int count, WordOrder order, Charset charset) {
        Objects.requireNonNull(order, "order");
        Objects.requireNonNull(charset, "charset");
        Objects.checkFromIndexSize(index, count, values.length);
        byte[] bytes = new byte[2 * count];
        for (int i = 0; i < count; i++) {
            int register = swap(values[index + i], order);
            bytes[2 * i] = (byte) (register >>> 8);
            bytes[2 * i + 1] = (byte) register;
        }
        int end = 0;
        while (end < bytes.length && bytes[end] != 0) {
            end++;
        }
        return new String(bytes, 0, end, charset);
    }

    /**
     * Gives a copy of the registers. A change to the copy does not change this sequence.
     *
     * @return a new array of values 0 to 65535
     */
    public int[] toArray() {
        return values.clone();
    }

    /**
     * Gives the bytes as they are on the line: two bytes for each register, the high byte first. No word order
     * applies.
     *
     * @return a new array of {@code 2 * size()} bytes
     */
    public byte[] toByteArray() {
        ByteBuffer bytes = ByteBuffer.allocate(2 * values.length);
        for (int value : values) {
            bytes.putShort((short) value);
        }
        return bytes.array();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof RegisterValues r && Arrays.equals(values, r.values);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(values);
    }

    @Override
    public String toString() {
        return "RegisterValues" + Arrays.toString(values);
    }

    private long bits(int index, int count, WordOrder order) {
        Objects.requireNonNull(order, "order");
        Objects.checkFromIndexSize(index, count, values.length);
        long result = 0;
        for (int i = 0; i < count; i++) {
            int at = order.lowWordFirst() ? count - 1 - i : i;
            result = result << 16 | swap(values[index + at], order);
        }
        return result;
    }

    private static int swap(int register, WordOrder order) {
        return order.bytesSwapped() ? (register & 0xFF) << 8 | register >>> 8 : register;
    }

    private static void requireRegister(int value) {
        if (value < 0 || value > 0xFFFF) {
            throw new IllegalArgumentException("register out of range 0-65535: " + value);
        }
    }

    private static void requireDecimals(int decimals) {
        if (decimals < MIN_DECIMALS || decimals > MAX_DECIMALS) {
            throw new IllegalArgumentException("decimals out of range -10 to 10: " + decimals);
        }
    }

    /**
     * Collects typed values into registers, for a write. The registers follow each other in the order of the calls.
     * Each method checks its value before it adds registers: a refused value leaves the builder as it was. A builder
     * is not thread-safe.
     *
     * {@snippet class=JavadocSnippetsTest region=write-typed-values}
     */
    public static final class Builder {

        private int[] registers = new int[8];
        private int size;

        private Builder() {
        }

        /**
         * Adds one register as it goes on the line, with no change of byte order.
         *
         * @param register 0 to 65535
         * @return this builder
         * @throws IllegalArgumentException if the value is out of range
         * @throws IllegalStateException    if the builder already holds 65536 registers
         */
        public Builder put(int register) {
            requireRegister(register);
            return putBits(register, 1, WordOrder.ABCD);
        }

        /**
         * Adds a signed 16-bit value in one register. Only the byte part of the order applies.
         *
         * @param value -32768 to 32767
         * @param order the order of the device
         * @return this builder
         * @throws IllegalArgumentException if the value is out of range
         * @throws IllegalStateException    if the builder would hold more than 65536 registers
         */
        public Builder putInt16(int value, WordOrder order) {
            return putInteger(value, IntegerType.INT16, order);
        }

        /**
         * Adds an unsigned 16-bit value in one register. Only the byte part of the order applies.
         *
         * @param value 0 to 65535
         * @param order the order of the device
         * @return this builder
         * @throws IllegalArgumentException if the value is out of range
         * @throws IllegalStateException    if the builder would hold more than 65536 registers
         */
        public Builder putUint16(int value, WordOrder order) {
            return putInteger(value, IntegerType.UINT16, order);
        }

        /**
         * Adds a signed 32-bit value in two registers.
         *
         * @param value the value
         * @param order the order of the device
         * @return this builder
         * @throws IllegalStateException if the builder would hold more than 65536 registers
         */
        public Builder putInt32(int value, WordOrder order) {
            return putBits(value, 2, order);
        }

        /**
         * Adds an unsigned 32-bit value in two registers.
         *
         * @param value 0 to 4294967295
         * @param order the order of the device
         * @return this builder
         * @throws IllegalArgumentException if the value is out of range
         * @throws IllegalStateException    if the builder would hold more than 65536 registers
         */
        public Builder putUint32(long value, WordOrder order) {
            return putInteger(value, IntegerType.UINT32, order);
        }

        /**
         * Adds a signed 64-bit value in four registers.
         *
         * @param value the value
         * @param order the order of the device
         * @return this builder
         * @throws IllegalStateException if the builder would hold more than 65536 registers
         */
        public Builder putInt64(long value, WordOrder order) {
            return putBits(value, 4, order);
        }

        /**
         * Adds an unsigned 64-bit value in four registers.
         *
         * @param value 0 to 18446744073709551615
         * @param order the order of the device
         * @return this builder
         * @throws IllegalArgumentException if the value is out of range
         * @throws IllegalStateException    if the builder would hold more than 65536 registers
         */
        public Builder putUint64(BigInteger value, WordOrder order) {
            return putInteger(Objects.requireNonNull(value, "value"), IntegerType.UINT64, order);
        }

        /**
         * Adds an IEEE 754 single-precision value in two registers. The bits of a NaN are kept.
         *
         * @param value the value
         * @param order the order of the device
         * @return this builder
         * @throws IllegalStateException if the builder would hold more than 65536 registers
         */
        public Builder putFloat(float value, WordOrder order) {
            return putBits(Float.floatToRawIntBits(value), 2, order);
        }

        /**
         * Adds an IEEE 754 double-precision value in four registers. The bits of a NaN are kept.
         *
         * @param value the value
         * @param order the order of the device
         * @return this builder
         * @throws IllegalStateException if the builder would hold more than 65536 registers
         */
        public Builder putDouble(double value, WordOrder order) {
            return putBits(Double.doubleToRawLongBits(value), 4, order);
        }

        /**
         * Moves the decimal point of a value and adds the integer that results. The builder never rounds: with 1
         * decimal, 21.5 gives 215, but 21.55 is refused. Round the value first if you must.
         *
         * @param value    the value
         * @param type     the integer that the device stores
         * @param order    the order of the device
         * @param decimals the number of decimals, -10 to 10
         * @return this builder
         * @throws IllegalArgumentException if the number of decimals is out of range, or if the value is not exact
         *                                  or does not fit the type
         * @throws IllegalStateException    if the builder would hold more than 65536 registers
         */
        public Builder putDecimal(BigDecimal value, IntegerType type, WordOrder order, int decimals) {
            Objects.requireNonNull(value, "value");
            Objects.requireNonNull(type, "type");
            requireDecimals(decimals);
            if (value.signum() == 0) {
                return putInteger(0, type, order);
            }
            // Check the size before any arithmetic: a value such as 1E1000000 is small but has a million digits.
            if ((long) value.precision() - value.scale() + decimals > MAX_INTEGER_DIGITS) {
                throw new IllegalArgumentException("value out of range for " + type + ": " + value);
            }
            if ((long) value.scale() - decimals >= value.precision()) {
                throw notExact(value, decimals, null);
            }
            BigInteger raw;
            try {
                raw = value.movePointRight(decimals).toBigIntegerExact();
            } catch (ArithmeticException e) {
                throw notExact(value, decimals, e);
            }
            return putInteger(raw, type, order);
        }

        /**
         * Adds text in a fixed number of registers. The bytes go in address order; only the byte part of the order
         * applies. Zero bytes fill the registers that the text leaves empty.
         *
         * @param value   the text
         * @param count   the number of registers, 1 or more
         * @param order   the order of the device
         * @param charset the character set of the device; it must be able to encode
         * @return this builder
         * @throws IllegalArgumentException if the count is less than 1, if the text is longer than {@code 2 * count}
         *                                  bytes, or if the character set cannot encode a character
         * @throws IllegalStateException    if the builder would hold more than 65536 registers
         */
        public Builder putString(String value, int count, WordOrder order, Charset charset) {
            Objects.requireNonNull(value, "value");
            Objects.requireNonNull(order, "order");
            Objects.requireNonNull(charset, "charset");
            if (count < 1) {
                throw new IllegalArgumentException("count must be 1 or more: " + count);
            }
            reserve(count);
            ByteBuffer encoded;
            try {
                encoded = charset.newEncoder().onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT).encode(CharBuffer.wrap(value));
            } catch (CharacterCodingException e) {
                throw new IllegalArgumentException("text cannot be encoded in " + charset, e);
            }
            if (encoded.remaining() > 2 * count) {
                throw new IllegalArgumentException(
                        "text needs " + encoded.remaining() + " bytes, " + count + " registers hold " + 2 * count);
            }
            byte[] bytes = new byte[2 * count];
            encoded.get(bytes, 0, encoded.remaining());
            for (int i = 0; i < count; i++) {
                registers[size + i] = swap((bytes[2 * i] & 0xFF) << 8 | bytes[2 * i + 1] & 0xFF, order);
            }
            size += count;
            return this;
        }

        /**
         * Gives the registers collected so far. The builder stays usable.
         *
         * @return the registers
         */
        public RegisterValues build() {
            return new RegisterValues(Arrays.copyOf(registers, size));
        }

        private static IllegalArgumentException notExact(BigDecimal value, int decimals, ArithmeticException cause) {
            String step = BigDecimal.ONE.scaleByPowerOfTen(-decimals).toPlainString();
            return new IllegalArgumentException("value is not a multiple of " + step + ": " + value, cause);
        }

        private Builder putInteger(long value, IntegerType type, WordOrder order) {
            return putInteger(BigInteger.valueOf(value), type, order);
        }

        private Builder putInteger(BigInteger value, IntegerType type, WordOrder order) {
            if (!type.holds(value)) {
                throw new IllegalArgumentException("value out of range for " + type + ": " + value);
            }
            return putBits(value.longValue(), type.registers(), order);
        }

        private Builder putBits(long bits, int count, WordOrder order) {
            Objects.requireNonNull(order, "order");
            reserve(count);
            for (int i = 0; i < count; i++) {
                int at = order.lowWordFirst() ? count - 1 - i : i;
                registers[size + at] = swap((int) (bits >>> Short.SIZE * (count - 1 - i)) & 0xFFFF, order);
            }
            size += count;
            return this;
        }

        private void reserve(int count) {
            if (count > MAX_BUILDER_REGISTERS - size) {
                throw new IllegalStateException("a builder holds at most 65536 registers");
            }
            if (size + count > registers.length) {
                registers = Arrays.copyOf(registers,
                        Math.min(MAX_BUILDER_REGISTERS, Math.max(size + count, 2 * registers.length)));
            }
        }
    }
}
