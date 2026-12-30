# Changelog

The changes in each released version of this library, the most recent first. Each version also has a release page on
GitHub, with how to get the files and how to verify them.

## 0.2.2 - 2026-12-30

- Security: one `discardInput()` of `SocketSerialChannel` now drops at most 64 KiB. Before, a peer that did not stop
  sending could hold the thread of the line.
- Compatibility: when more than 64 KiB wait, one call leaves the rest. The UDP channel already had a limit of 64
  datagrams.
- Documentation: the reference page of the serial channels gives both limits.

## 0.2.1 - 2026-12-27

- Security: on an RTU line with several slaves, the decoder of a slave no longer reads the response of another slave as a
  request. Before, it could then take a valid frame in the data of that response as a command.
- Correction: a slave no longer loses a request that follows the exception response of another slave without a silence.
- Correction: the responses of other slaves no longer count as checksum errors.
- Compatibility: the packages for applications did not change. The correction has an effect on modbus-server only.
- Documentation: the page about the codecs tells how the decoder of a slave follows a shared line.
- Documentation: the issue form for protocol anomalies takes the anomaly report only. Send a report of `modbus probe` by
  e-mail: it holds the address and the values of a device.

## 0.2.0 - 2026-12-25

- Failures: `ModbusException.delivery()` tells if the request was not sent, was answered, or has an unknown result.
  `tolerance()` names the setting that accepts the fault.
- Failures: `ModbusTimeoutException.received()` tells what came back before the time limit. Examples are invalid bytes, a
  wrong check value or another unit.
- Statistics: `Statistics.unit(…)` and `units()` give the counters of each unit, for 256 units at most.
  `DiagnosticEvent.unit()` gives the unit of an event.
- Compatibility: the records `Statistics` and `DiagnosticEvent` have one more component. The earlier constructors stay.
  Change the record patterns that take them apart.
- Values: `getUint64`, `putUint64` and the type `UINT64` read and write unsigned 64-bit integers.
  `RegisterValues.toByteArray()` gives the bytes.
- Compatibility: `IntegerType` and `ValueType` have the new constant `UINT64`. A `switch` over all their constants needs
  one more case.
- Points: a point can be one bit of a register, with `Point.bit` or the column `bit` of a CSV point map. A register can
  also be a `BOOL`: it is true when it is not 0.
- Points: a value that a point refuses gives a `PointValueException` with a reason. It is a subclass of
  `IllegalArgumentException`.
- Points, correction: a float point now encodes to the nearest number. Before, some numbers lost their last digit, and the
  largest were refused.
- Serial line: the baud rate starts at 110 bit/s. Before, the lowest was 300 bit/s.
- Serial line: the documentation of `SerialChannel` now gives its thread contract, for those who write an adapter.
- Serial frames over UDP, correction: a late or double reply no longer answers the next request. An open that cannot find
  the gateway closes its socket.
- Security: the documentation tells how to turn on the certificate revocation check of the Java runtime.
- Documentation: the pages have a new structure and new addresses. There is a new tutorial, and an issue form for protocol
  anomalies.

## 0.1.3 - 2026-12-22

- New package `com.monindo.protocol.modbus.points`. A `Point` has a name, a table, an address, a value type, a word
  order, a scale and an offset.
- A `PointMap` holds up to 10,000 points. It reads and writes CSV, with addresses such as `hr:10` or `40011`.
- A point decodes registers into a value and encodes a value into registers. For integer types, it never rounds.
- The new page "Point map reference" gives the types, the values and the CSV columns.
- Security: the CSV reader limits the size of a file, of a line and of a map. A line with a problem gives no point. The
  library opens no file itself.
- New method `DecodeException.detail()` gives the description of the failure, without the reason and the input bytes.
- After `close()` of a client or a server, your `DiagnosticListener` still gets the waiting events. The library no longer
  interrupts it.
- A second `ModbusTls` build now fails with `IllegalStateException`. Call `identity(...)` again before you build again.
- The library is now published in the Maven repository https://maven.monindo.com. Add this repository to your build.
- The README links to the API documentation and the SBOM, and tells how to verify a file.

## 0.1.2 - 2026-12-19

- Breaking: `WordOrder` has four orders: `ABCD`, `CDAB`, `BADC` and `DCBA`. Each one gives the order of the registers
  and the order of the two bytes in each register.
- Breaking: this release removes `RegisterConversions` and `RegisterByteOrder`. The typed getters of `RegisterValues`
  and its builder replace them.
- `RegisterValues` reads 16-bit and 32-bit integers, signed or unsigned, 64-bit integers, floats, doubles and text.
  `getDecimal` reads an integer with -10 to 10 decimals as an exact `BigDecimal`.
- `RegisterValues.builder()` writes the same types. It never rounds. It refuses a value out of range, an inexact
  decimal, and text that does not fit or cannot be encoded.
- The new page "Data types reference" gives each type, each word order and the names that device manuals use.
- Anomaly reports: with `anomalyReports(true)` on its builder, the client or the server logs one line for each protocol
  anomaly. The new page "Anomaly reports" describes the line and its fields.
- Security: in the frames of a report, the library removes device identification texts, file record contents and
  device-specific data. It replaces the peer address with a documentation address. Register addresses and values stay.
- Security: the library logs the same anomaly again at most once an hour, and at most 10 reports a minute. A flood of
  bad frames does not fill the log.
- Security: when an unexpected exception escapes a decoder, the report asks you to send it privately, not in a public
  issue.
- API documentation: each public type gives its ranges, defaults and exceptions, and the section of the specification.
  The examples compile with the tests.
- API documentation: it no longer shows the packages `codec` and `transport`, which only the client and the server can
  use. Its footer names the AGPL licence.
- Security: GitHub no longer builds the files for Maven Central and no longer records their build provenance. The
  repository has no GitHub workflow now.
- A new `CHANGELOG.md` lists the changes of each version. The README links to it.
- Build: `mvn -B install` now also makes the API documentation. A missing or broken documentation comment fails the
  build.

## 0.1.1 - 2026-12-16

- No change to the code, the tests or the documentation. The library behaves as in 0.1.0.
- Maven Central has the library, as `com.monindo.protocol:modbus-common:0.1.1`. Do not add it alone: modbus-client and
  modbus-server bring it.
- The POM gives the project page and the developer, as Maven Central requires.
- A GitHub workflow builds and tests the release tag on Java 21, and makes the files for Maven Central. GitHub records
  the build provenance of each jar.

## 0.1.0 - 2026-12-16

- First public release.
- Values, unit identifiers and exceptions, and the codecs of every Modbus function code and exception code.
- Framing for Modbus TCP (MBAP), RTU and ASCII.
- A serial channel interface, and channels that carry serial frames over TCP or UDP.
- The TLS settings of Modbus/TCP Security, with the role of the peer from its certificate.
- Diagnostic events, with a limit on every queue, count and decoder.
