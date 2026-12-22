# Point map reference

Package `com.monindo.protocol.modbus.points`. A point is a named value of a device. The package turns registers into
a value and back. It does not connect to a device: the client does the reads and the writes.

## Types

| Type | Content |
|---|---|
| `Point` | name, optional unit id, table, address, value type, length, word order, scale, offset, unit of measure |
| `PointMap` | points in order, with unique names, at most 10 000 |
| `PointValue` | `Bit`, `Decimal`, `NotFinite` or `Text` |
| `ValueType` | `BOOL`, `INT16`, `UINT16`, `INT32`, `UINT32`, `INT64`, `FLOAT32`, `FLOAT64`, `STRING` |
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

## Values

A numeric value is `raw * scale + offset`. `encode` does not round an integer type: it refuses a value that the point
cannot hold exactly. A float type takes the nearest number. Text uses ISO-8859-1.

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

A line with a problem gives no point. `requireValid()` fails if a line has a problem. A file has at most 4 194 304
characters, and a line at most 4096.

A name cannot look like an address and cannot start with `#`. A spreadsheet program can read a field that starts with
`=` as a formula.
