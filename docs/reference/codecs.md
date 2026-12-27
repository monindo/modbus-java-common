# Values, codecs and framing

Reference for the types of modbus-common.

## Public package `com.monindo.protocol.modbus`

Applications can use this package. All its values are immutable. A value outside its range gives
`IllegalArgumentException` when you create it.

| Type | Content |
|---|---|
| `UnitId` | 0 to 255. On a serial line, 0 is broadcast and 1 to 247 are slaves |
| `Address` | PDU address, 0 to 65535, zero-based |
| `Quantity` | 1 to 65535; each function has its own limit |
| `FunctionCode`, `ExceptionCode` | the number as received, with names for the defined codes |
| `RegisterValues`, `CoilValues`, `DataBytes` | copied arrays |
| `DeviceIdentification` | the objects of a device identification answer |
| `WordOrder`, `IntegerType` | typed values in registers; see the [data types reference](data-types.md) |
| `ModbusException` | base class of the failures |
| `ModbusExceptionResponse` | a server answered with an exception code |
| `DecodeException` | received bytes are not valid; it shows at most 16 of them |

## Internal package `com.monindo.protocol.modbus.codec`

Only the modbus-client and modbus-server modules can use this package.

| Type | Content |
|---|---|
| `ModbusRequest`, `ModbusResponse` | one record for each function code |
| `PduCodec` | PDU encoding and decoding |
| `RequestValidator` | the exception code that a server answers before it touches data |
| `Mbap` | the Modbus TCP header |
| `RtuFramer`, `RtuDecoder` | RTU frames and their search in a byte stream |
| `AsciiFramer`, `AsciiDecoder` | ASCII frames and their search in a byte stream |
| `Crc16`, `Lrc` | check values |
| `Limits` | protocol limits |

## Function codes

The codecs know functions 01 to 08, 11, 12, 15 to 17, 20 to 24, and 43 with MEI type 14. Function 43 with another
MEI type keeps its data as raw bytes. An unknown function code keeps its number and its data.

## Sizes

| Unit | Maximum |
|---|---|
| PDU | 253 bytes |
| Modbus TCP unit | 260 bytes |
| RTU frame | 256 bytes |
| ASCII frame | 513 characters |

## Order of the request checks

1. Function code.
2. Quantity, byte count and field values: exception 03.
3. Address range: exception 02.

## RTU frame search

The decoder takes the expected length of a frame from its function code, and then checks the CRC.

| Case | Behaviour |
|---|---|
| The content gives no length (unknown function, diagnostics sub-function 00) | the frame ends at the line silence |
| Wrong CRC | the decoder drops bytes until it finds a frame |
| A frame lies wholly inside a frame with a wrong CRC | the decoder does not accept it |
| Line silence with an incomplete frame | the decoder discards the buffered bytes |

The decoder does not measure time. The caller reports a silence with `endOfFrame()`.

The decoder of a slave (`RtuDecoder.ofSlave`) is for a line that other slaves share. Their responses also arrive, and
a response has another layout than a request.

| Case | Behaviour |
|---|---|
| A request to another slave | the decoder gives it, and then expects the response of that slave |
| The response of another slave | the decoder takes it as one frame, counts it and does not give it |
| The same request again, because that slave did not answer | the decoder gives it again |
| A frame for an address of this slave | always a request |

## ASCII frame search

A `:` always starts a new frame. The characters are `0` to `9` and `A` to `F`. Lower-case letters are not accepted.
The frame ends with CR LF. The caller applies the time limit between characters.
