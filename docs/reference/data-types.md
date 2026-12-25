# Data types reference

A Modbus register holds 16 bits. Wider values, text and values with decimals use one or more registers. The standard
does not say how. Each device has its own layout: read the manual of the device.

`RegisterValues` reads these values with typed getters. `RegisterValues.Builder` writes them. The index of a getter
is a position in the `RegisterValues`, not a Modbus address.

**A 16-bit value also has an order.** `ABCD` and `CDAB` give the register as it is. `BADC` and `DCBA` swap its two
bytes. When a device stores its 32-bit values with swapped bytes, its 16-bit values are often not swapped: read the
manual.

## Word order

`WordOrder` tells where the bytes of a value are. The letters A to D name the bytes of a 32-bit value. A is the most
significant byte. There is no default: give the order of the device in each call.

| Order | Register order | Bytes in a register | 32-bit value | 64-bit value | 16-bit value and text |
|---|---|---|---|---|---|
| `ABCD` | most significant first | as the standard says | AB CD | AB CD EF GH | AB |
| `CDAB` | least significant first | as the standard says | CD AB | GH EF CD AB | AB |
| `BADC` | most significant first | swapped | BA DC | BA DC FE HG | BA |
| `DCBA` | least significant first | swapped | DC BA | HG FE DC BA | BA |

Some manuals use other names:

| Manual says | Order |
|---|---|
| big-endian, high word first | `ABCD` |
| word swap, low word first, little-endian word order | `CDAB` |
| byte swap | `BADC` |
| little-endian | `DCBA` |

The registers of a text stay in address order.

## Getters

| Method | Registers | Result |
|---|---|---|
| `get(index)` | 1 | the register as received, 0 to 65535 |
| `getInt16(index, order)` | 1 | `int`, -32768 to 32767 |
| `getUint16(index, order)` | 1 | `int`, 0 to 65535 |
| `getInt32(index, order)` | 2 | `int` |
| `getUint32(index, order)` | 2 | `long`, 0 to 4294967295 |
| `getInt64(index, order)` | 4 | `long` |
| `getUint64(index, order)` | 4 | `BigInteger`, 0 to 18446744073709551615 |
| `getFloat(index, order)` | 2 | `float`, IEEE 754 single precision |
| `getDouble(index, order)` | 4 | `double`, IEEE 754 double precision |
| `getDecimal(index, type, order, decimals)` | 1, 2 or 4 | `BigDecimal`, exact |
| `getString(index, count, order, charset)` | `count` | `String` |

A getter that needs a register after the end gives `IndexOutOfBoundsException`.

`toArray()` gives the registers. `toByteArray()` gives their bytes as they were on the line, two for each register.

## Builder

`RegisterValues.builder()` gives an empty builder. Each method adds registers at the end and returns the builder.
`build()` gives the registers collected so far.

| Method | Registers | Accepted values |
|---|---|---|
| `put(register)` | 1 | 0 to 65535, with no change of byte order |
| `putInt16(value, order)` | 1 | -32768 to 32767 |
| `putUint16(value, order)` | 1 | 0 to 65535 |
| `putInt32(value, order)` | 2 | any `int` |
| `putUint32(value, order)` | 2 | 0 to 4294967295 |
| `putInt64(value, order)` | 4 | any `long` |
| `putUint64(value, order)` | 4 | a `BigInteger` from 0 to 18446744073709551615 |
| `putFloat(value, order)` | 2 | any `float` |
| `putDouble(value, order)` | 4 | any `double` |
| `putDecimal(value, type, order, decimals)` | 1, 2 or 4 | see [Values with decimals](#values-with-decimals) |
| `putString(value, count, order, charset)` | `count` | see [Text](#text) |

A value that is not accepted gives `IllegalArgumentException`, and the builder stays as it was. A builder holds at
most 65 536 registers. One more gives `IllegalStateException`. A builder is not thread-safe.

The builder keeps the bits of a NaN float or double.

## Values with decimals

Many devices store an integer and give its unit in the manual, for example 0.1 °C or 0.01 kWh. Give the integer type
and the number of decimals. `getDecimal` moves the decimal point of the integer. The result is exact.

| Manual says | `decimals` | Raw value 2345 gives |
|---|---|---|
| unit 1 | 0 | 2345 |
| unit 0.1, or divide by 10 | 1 | 234.5 |
| unit 0.01, or divide by 100 | 2 | 23.45 |
| multiply by 100 | -2 | 234500 |

`decimals` is -10 to 10. Some devices give the power of ten in a scale-factor register, for example -2 for 0.01.
Use its opposite as `decimals`: 2.

`IntegerType` gives the integer that the device stores:

| Type | Registers | Range |
|---|---|---|
| `INT16` | 1 | -32768 to 32767 |
| `UINT16` | 1 | 0 to 65535 |
| `INT32` | 2 | -2147483648 to 2147483647 |
| `UINT32` | 2 | 0 to 4294967295 |
| `INT64` | 4 | -9223372036854775808 to 9223372036854775807 |
| `UINT64` | 4 | 0 to 18446744073709551615 |

`putDecimal` does not round. With 1 decimal, 21.5 gives 215, but 21.55 gives `IllegalArgumentException`. Round the
value first with `BigDecimal.setScale` if you must. A value outside the range of the type also gives
`IllegalArgumentException`.

## Text

A register holds two bytes of text. The first byte is the high byte of the register, unless the order swaps the bytes.

| Step | `getString` | `putString` |
|---|---|---|
| Length | reads `count` registers | writes `count` registers |
| End | the first zero byte ends the text | zero bytes fill the registers after the text |
| Character set | a byte that is not valid becomes U+FFFD | a character that the set cannot encode gives `IllegalArgumentException` |
| Too long | not applicable | more than `2 * count` bytes gives `IllegalArgumentException` |

Give the character set of the device, for example `StandardCharsets.US_ASCII` or `StandardCharsets.ISO_8859_1`.
Do not use a character set with zero bytes inside its characters, such as UTF-16. Some devices fill a text with
spaces instead of zero bytes. `getString` keeps these spaces: use `String.strip()` to remove them.
