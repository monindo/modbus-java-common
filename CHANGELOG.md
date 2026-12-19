# Changelog

The changes in each released version of this library, the most recent first. Each version also has a release page on
GitHub, with how to get the files and how to verify them.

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
