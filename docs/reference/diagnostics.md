# Diagnostics reference

## Failures

Each failure is a subclass of `ModbusException`.

| Class | Meaning |
|---|---|
| `ModbusExceptionResponse` | the server answered with an exception code |
| `ModbusTimeoutException` | no answer within the time limit |
| `ModbusConnectionException` | no connection, or the connection was lost or closed |
| `ModbusOverloadException` | a bound was reached; nothing was sent |
| `ModbusProtocolException` | an answer did not agree with its request |
| `DecodeException` | bytes did not follow the protocol |

`delivery()` of a failure tells if the device can have received the request:

| `Delivery` | Meaning | A write |
|---|---|---|
| `NOT_SENT` | no byte of the request was sent | is not done; you can send it again |
| `UNKNOWN` | the request was sent, or a part of it, and no answer came | can be done or not done: read the value |
| `ANSWERED` | the device answered | an exception response refuses it; after another fault, read the value |

`tolerance()` names the builder setting that accepts the fault, for example `ClientTolerance.EXTRA_DATA`. It is empty
when no setting accepts it.

`received()` of a `ModbusTimeoutException` tells what came in place of the answer. It can have several values:

| `Received` | Meaning | Look at |
|---|---|---|
| empty | nothing came | the power, the wires, the address of the device |
| `INVALID_BYTES` | bytes that are not a frame | the speed and the parity, a second master |
| `WRONG_CHECK` | a frame with a wrong CRC or LRC | the wires, the end of the line, noise |
| `OTHER_UNIT` | a frame from another unit | two devices with one address, a late answer |
| `WRONG_PROTOCOL_ID` | a TCP response whose protocol id is not 0 | the gateway or the device |

## Events

Give a `DiagnosticListener` to the builder. The library calls it on its own thread.
A slow listener delays no request. At most 256 events wait; more are dropped and counted.
An exception from the listener is ignored.

| Event type | Meaning |
|---|---|
| `CONNECTED`, `DISCONNECTED`, `RECONNECTED` | state of a connection or line |
| `TIMEOUT`, `RETRY` | a request got no answer; a read was sent again |
| `MALFORMED_FRAME` | bytes did not follow the protocol |
| `UNEXPECTED_REPLY` | an answer that no request waits for, or from another unit |
| `REQUEST_DENIED` | a policy of the server refused a request |
| `CONNECTION_REJECTED` | the server refused or closed a connection |
| `OVERLOAD`, `RATE_LIMITED` | a bound of requests was reached |
| `TLS_HANDSHAKE_FAILED` | a TLS connection could not be made |
| `MODEL_FAILURE` | the data model or a policy of the application failed |
| `FAULT_TOLERATED` | a fault was accepted because a tolerance of the builder permits it |

An event holds a type, a peer, a short text and, when it is about one unit, the unit id. It holds no key, no password
and no raw message.

## Log

The library also writes each event to `System.Logger`, under the name `com.monindo.protocol.modbus`, with or without a
listener. By default, the JDK sends it to `java.util.logging`.

A line has this form: `modbus <event type> <peer>: <text>`.

| Level | Events |
|---|---|
| `ERROR` | `MODEL_FAILURE` |
| `WARNING` | refusals, faults, time-outs, overload and accepted faults |
| `INFO` | `CONNECTED`, `DISCONNECTED`, `RECONNECTED` |
| `DEBUG` | `RETRY` |

| Text in a line | Meaning |
|---|---|
| `refused by strict mode. To accept it, add .tolerate(X) to the builder` | strict mode refused a fault; the builder flag `X` accepts it |
| `accepted by X` | the tolerance `X` accepted the fault |
| `refused by policy. The builder method .name(...) decides` | the server does not permit this peer or operation |
| `refused by a limit. Set it with .name(...) on the builder` | a limit is reached |

One kind of line is written at most 10 times in a minute. The next line says how many were not written.

With `anomalyReports(true)` on the builder, the client and the server also write a report of each protocol anomaly,
under the name `com.monindo.protocol.modbus.anomaly`. The [anomaly reports](anomaly-reports.md) page describes
these lines.
The counters stay exact. A line holds no bytes of a message.

## Counters

`statistics()` gives the number of requests, successes, exceptions by code, events by type, dropped events,
serial checksum errors and discarded serial bytes.

`statistics().unit(id)` gives the requests, the successes, the exceptions by code and the events of one unit. A unit
without requests has only zeros. `statistics().units()` gives all the units that have a count, at most 256.
