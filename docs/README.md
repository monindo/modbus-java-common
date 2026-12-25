# Documentation of modbus-java-common

Start with [Decode your first registers](tutorials/first-point-map.md). Then use the how-to guides for a task, and the
reference for exact names and defaults.

This library is the shared layer. The client, the server and the serial port adapter have their own documentation in
their repositories.

## Tutorials

| Page | Content |
|---|---|
| [Decode your first registers](tutorials/first-point-map.md) | Give names to registers, decode them, encode a value and see a refused one |

## How-to guides

| Page | Content |
|---|---|
| [Create certificates for tests](how-to/create-test-certificates.md) | Keys, certificates and roles with `keytool` |

## Reference

| Page | Content |
|---|---|
| [Values, codecs and framing](reference/codecs.md) | Values, decoding and framing behaviour |
| [Data types reference](reference/data-types.md) | Wide values, floats, text and values with decimals in registers |
| [Point map reference](reference/point-map.md) | Named points, value types and the CSV map |
| [Serial channel reference](reference/serial-channel.md) | Line settings, channels, serial frames over TCP and UDP |
| [TLS reference](reference/tls.md) | Protocols, cipher suites, certificates and roles |
| [Diagnostics reference](reference/diagnostics.md) | Failures, events and counters |
| [Anomaly reports](reference/anomaly-reports.md) | The report line, its fields and what the library removes |
| [Dependency licences](reference/dependency-licenses.md) | Licences of what the library uses |

## Maintenance

Each page describes the current code. Update a page when the public API, a default or a behaviour that it describes
changes. `DocsConsistencyTest` checks that every page is in this index and that its links resolve.
