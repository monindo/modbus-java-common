# Point map reference

Package `com.monindo.protocol.modbus.points`. A point is a named value of a device. The package turns registers into
a value and back. It does not connect to a device: the client does the reads and the writes.

## Types

| Type | Content |
|---|---|
| `Point` | name, optional unit id, table, address, value type, bit, length, word order, scale, offset, unit of measure |
| `PointMap` | points in order, with unique names, at most 10 000 |
| `PointValue` | `Bit`, `Decimal`, `NotFinite` or `Text` |
| `ValueType` | `BOOL`, `INT16`, `UINT16`, `INT32`, `UINT32`, `INT64`, `UINT64`, `FLOAT32`, `FLOAT64`, `STRING` |
| `Table` | coils, discrete inputs, input registers, holding registers |

## Create a point

| Method | Table | Default type |
|---|---|---|
| `Point.coil(name, address)` | coils | `BOOL` |
| `Point.discreteInput(name, address)` | discrete inputs | `BOOL` |
| `Point.inputRegister(name, address)` | input registers | `UINT16` |
| `Point.holdingRegister(name, address)` | holding registers | `UINT16` |

Addresses are zero-based. A number of 2 or 4 registers must have a word order: `build()` refuses it without one.
A `STRING` must have a length in registers.

### Bits of a register

`Point.holdingRegister("fault", 20).bit(3)` is one bit of a register, with the type `BOOL`. Bit 0 is the lowest bit
and bit 15 the highest. The byte order of the point applies first, as for a 16-bit number.

A `BOOL` of a register without `bit` is true when the register is not 0.

`encode` refuses a `BOOL` of a register: it does not know the other bits. The client can write one bit with function
22.

## Values

A numeric value is `raw * scale + offset`. `encode` does not round an integer type: it refuses a value that the point
cannot hold exactly. Text uses ISO-8859-1.

A float type takes the nearest number. A value halfway between two numbers goes to the one whose last bit is 0. With a
scale of 1, `encode` rounds only once: a finite number that you read is written back unchanged, except that negative
zero becomes zero. With another scale, `encode` divides with 34 digits before it rounds to the type.

A number has at most 400 digits, and at most 400 decimals. For a `double`, use `BigDecimal.valueOf(d)`:
`new BigDecimal(d)` can have more decimals when `d` is very small.

A refused value gives `PointValueException`, a subclass of `IllegalArgumentException`. `reason()` tells why:

| Reason | Meaning |
|---|---|
| `WRONG_KIND` | another kind of value, for example a text for a number |
| `NOT_EXACT` | the raw integer cannot hold the value; round it first |
| `OUT_OF_RANGE` | too small or too large for the type, or more than 400 digits or decimals |
| `TEXT_TOO_LONG` | more characters than the registers hold |
| `TEXT_NOT_ENCODABLE` | a character that is not in ISO-8859-1 |
| `NOT_WRITABLE` | the table cannot be written, the point is a `BOOL` of a register, or the settings of the client do not permit the function that the write needs |

## CSV map

`PointMap.readCsv(reader)` reads a map, and `map.toCsv(out)` writes one.

| Column | Content | When empty or absent |
|---|---|---|
| `name` | 1 to 64 characters | required |
| `address` | `hr:10` (zero-based) or `40011` | required |
| `unit` | 0 to 255 | no unit |
| `type` | the value type in lower case | `bool` or `uint16` |
| `length` | registers of a text | from the type |
| `order` | `abcd`, `cdab`, `badc`, `dcba` | `abcd` |
| `scale` | a number, not 0 | 1 |
| `offset` | a number | 0 |
| `measure` | unit of measure | none |
| `bit` | 0 to 15, one bit of a register | the whole register |

`toCsv` writes the column `bit` only when a point uses it.

A line with a problem gives no point. `requireValid()` fails if a line has a problem. A file has at most 4 194 304
characters, and a line at most 4096.

A name cannot look like an address and cannot start with `#`. A spreadsheet program can read a field that starts with
`=` as a formula.
