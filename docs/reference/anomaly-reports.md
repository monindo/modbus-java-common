# Anomaly reports

An anomaly report describes one protocol anomaly: a frame from a peer that the library cannot decode, or a response
that does not answer its request. The library writes a report only when `anomalyReports(true)` is set on the builder
of `ModbusClient` or `ModbusServer`. The default is `false`.

The library sends no report anywhere. It writes each report as one line to a log. You decide what to send.

## The line

The library writes each report as one log record, on one line:

| Item | Value |
|---|---|
| Logger | `System.Logger` named `com.monindo.protocol.modbus.anomaly` |
| Level | `WARNING` |
| Thread | a virtual thread named `modbus-anomaly` |
| Text | a sentence, then the report as compact JSON |

The sentence of an anomaly:

```text
Modbus anomaly report 5f0c21d9 (MALFORMED_FRAME). Please report it: open https://github.com/monindo/modbus-java-client/issues/new?template=protocol-anomaly.yml&title=Protocol+anomaly+pdu%2FMALFORMED_FRAME%2Fread-holding-registers%2F9a3e and paste this whole line (texts, file records and addresses are removed). {"schema":"modbus-anomaly/1",...}
```

The link opens the issue form of the library that found the anomaly: `modbus-java-client` or `modbus-java-server`.
The issue title holds the signature of the anomaly.

When an unchecked exception escaped a decoder of the library, the sentence is different, and has no issue link:

```text
Modbus anomaly report 0c4e1a77 (MALFORMED_FRAME): possible security issue in the library. Do not open a public issue: send this whole line privately, as https://github.com/monindo/modbus-java-server/security/policy says. {"schema":"modbus-anomaly/1",...}
```

## The diagnostic event and the exception

The anomaly also gives its usual diagnostic event. When the library writes a report, or wrote one for the same
anomaly in the last hour, the detail of the event ends with `(report <id>)`. The event never holds the frame.

| Event type | Reported when |
|---|---|
| `MALFORMED_FRAME` | an MBAP header or a PDU does not decode; a request or a response has bytes after its end; an MBAP header has another protocol id than 0, on the server |
| `UNEXPECTED_REPLY` | a response decodes but does not answer its request; a response comes from another unit; an MBAP header has another protocol id than 0, on the client |

When a client request fails because of the anomaly, the message of its `DecodeException` or
`ModbusProtocolException` also contains `(report <id>)`.

These anomalies give no report:

- a serial frame with a bad CRC or LRC: the library does not keep its bytes,
- a reply after its time-out, and a reply with an unknown transaction id,
- a fault that a tolerance of the builder accepted,
- an event that the rate limit of diagnostic events dropped.

## The report

The report is a JSON object. Strings use printable ASCII only: the library writes `?` in place of other characters.

| Field | Type | Content |
|---|---|---|
| `schema` | string | `modbus-anomaly/1` |
| `id` | string | 8 hexadecimal digits, random |
| `signature` | string | `<stage>/<event type>/<function>/<hash>`; below |
| `security` | boolean | `true` when an unchecked exception escaped a decoder |
| `time` | string | UTC time of the report, to the second |
| `library` | object | artifact name → version, for `modbus-common` and the `modbus-client` or `modbus-server` in use |
| `java` | string | the Java runtime version |
| `os` | string | the operating system name, at most 40 characters |
| `role` | string | `client` or `server` |
| `transport` | string | `tcp`, `tls` (Modbus/TCP Security), `rtu` or `ascii` |
| `tolerances` | array | the names of the tolerances set on the builder; absent when there are none |
| `event` | object | below |
| `peer` | object | below; absent when the peer is unknown |
| `frames` | array | one or two frames; below |
| `occurrences` | integer | how many times this anomaly occurred since the first report of it |

### `event`

| Field | Content |
|---|---|
| `kind` | the diagnostic event type |
| `stage` | where the check stopped: `mbap` (the MBAP header), `pdu` (the PDU does not decode) or `exchange` (the frame decodes but does not answer its request) |
| `frame` | the index of the frame at fault in `frames`: the last frame |
| `message` | the detail of the event, without the report id and without raw bytes, at most 300 characters |
| `reason` | the `DecodeException.Reason`, when the frame does not decode |
| `function` | the function code, 1 to 127, without the exception bit; absent when it is not known |
| `unit` | the unit id of the request; absent when it is not known |
| `site` | only when `security` is `true`: the class and method where the exception started |
| `stack` | only when `security` is `true`: the library frames of the stack, as `class.method:line`, at most 16 |

### `peer`

| Field | Content |
|---|---|
| `address` | the peer, with a documentation address in place of the real one: `192.0.2.10:502`, `[2001:db8::a]:502` or `serial`; a server writes no port |
| `vendorName`, `productCode`, `revision` | on a client only: the basic device identification (objects 0, 1 and 2) of the unit, when the application read it with `readDeviceIdentification`; at most 64 characters each |

The client sends no request to get the identification. It keeps what the application read, for each unit id.

### `frames`

| Field | Content |
|---|---|
| `dir` | `in`: the frame was received; `out`: the client sent it |
| `layer` | where the frame starts: `mbap` (a whole Modbus TCP unit, or an MBAP header alone) or `pdu` (the function code) |
| `hex` | the octets, redacted, in hexadecimal |
| `sha256` | the SHA-256 of the redacted octets, in hexadecimal |
| `redacted` | the octets that the library changed: `offset`, `length` and `why` for each range |

A client report holds the request first (`out`), then the response (`in`). A server report holds the request alone.
A serial frame is written as its PDU: the address and the CRC or LRC are left out.

## What the library removes

The library copies the frame before it writes the report. It never changes the frame that it received.

| `why` | What | Replaced with |
|---|---|---|
| `text` | the values of device identification objects (function 43, MEI type 14), in a response | `x` for each octet |
| `file-data` | the contents of file records (functions 20 and 21) | zeros |
| `device-data` | the data of Report Server ID (function 17), of other MEI types, and of function codes that the library does not know | zeros |

The peer address is never in the report: the `peer` object has a documentation address in its place.

What stays: the function code, the addresses, quantities and values of coils and registers (functions 1 to 8, 11, 12,
15, 16, 22, 23 and 24), and exception codes. When one of these must stay private, do not send the line.

## Limits

| Limit | Value |
|---|---|
| Reports of one anomaly | one; then again at most once an hour, with `occurrences` |
| Reports in one minute | 10; the anomalies after these are not reported |
| Different anomalies kept | 256; a new anomaly after these is not reported until the client or the server restarts |
| Frames | at most two: the request of a client, and the received frame |

One anomaly is one event type, one stage, one function and one detail, with its numbers ignored, from one vendor. The
same anomaly of another vendor gets its own report.

## The signature

The signature groups reports of the same anomaly. Its parts: the stage, the event type, the function name (`-` when
it is not known), and the first 4 hexadecimal digits of a SHA-256 of the event type, the stage, the function, the
reason and the detail with its numbers ignored. Example: `pdu/MALFORMED_FRAME/read-holding-registers/9a3e`.

The function name is the name of the function code in lower case, with `-` between the words, for example
`write-multiple-registers`. A function code that the library does not know is `function-<code>`, for example
`function-65`.
