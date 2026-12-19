# modbus-java-common

[![Maven Central](https://img.shields.io/maven-central/v/com.monindo.protocol/modbus-common?label=Maven%20Central)](https://central.sonatype.com/artifact/com.monindo.protocol/modbus-common)
[![Licence](https://img.shields.io/github/license/monindo/modbus-java-common)](LICENSE)
[![Java 21](https://img.shields.io/badge/Java-21%2B-orange)](https://openjdk.org/projects/jdk/21/)

The shared layer of the Monindo Modbus libraries for Java: values, codecs, framing, serial channels and TLS settings.
Applications use it through the client or the server. It is part of the
[Monindo protocol libraries](#monindo-protocol-libraries).

`com.monindo.protocol:modbus-common` · Java 21 or later · AGPL-3.0-only · no runtime dependency outside the JDK

**Tested through the client and the server:** see the compatibility matrices of
[modbus-java-client](https://github.com/monindo/modbus-java-client/blob/main/docs/modbus/compatibility.md) and
[modbus-java-server](https://github.com/monindo/modbus-java-server/blob/main/docs/modbus/compatibility.md).

## Good at

- Codecs for each public function code and exception code, as Java records.
- Modbus TCP, RTU and ASCII framing. A serial decoder takes no frame from inside a damaged or incomplete frame.
- Each decoder checks each length against the remaining input before use, and fails with one typed exception.
- Serial channels: an interface for your own port driver, and RTU or ASCII frames over TCP or UDP for gateways.
- Modbus/TCP Security settings: TLS 1.3 or 1.2 from the Java platform, forward-secret suites only, and the role in a
  client certificate.
- Typed failures, events and counters, shared by the client and the server.

## Good to know

- Version 0.x: the API can change before 1.0.
- The public API is in the packages `com.monindo.protocol.modbus`, `com.monindo.protocol.modbus.serial` and
  `com.monindo.protocol.modbus.tls`. The other packages are for the client and the server only.
- The decoders do not measure time. The caller reports the silence at the end of an RTU frame.
- The library does not check certificate revocation. The Java platform offers no cipher suite without encryption.
  The Maximum Fragment Length extension needs a system property of the Java platform.
- The SEMI E54.9 profile for semiconductor equipment is not implemented.

## Quick start

Do not add this library alone. To read and write the data of devices, add the client: see the
[client quick start](https://github.com/monindo/modbus-java-client#quick-start). To give the data of your application
to Modbus clients, add the server: see the [server quick start](https://github.com/monindo/modbus-java-server#quick-start).
Both bring this library.

## Documentation

| You want to | Read |
|---|---|
| Look up values, decoding and framing | [Codec reference](docs/modbus/codec-reference.md) |
| Write a serial channel, or use a gateway over TCP or UDP | [Serial channel reference](docs/modbus/serial-channel-reference.md) |
| Configure Modbus/TCP Security | [TLS reference](docs/modbus/tls-reference.md) |
| Understand failures, events and counters | [Diagnostics reference](docs/modbus/diagnostics-reference.md) |
| Read an anomaly report | [Anomaly reports](docs/modbus/anomaly-reports.md) |
| Make certificates for tests | [Create certificates for tests](docs/modbus/create-test-certificates.md) |
| See every page | [Documentation](docs/README.md) |
| See what changed in each version | [Changelog](CHANGELOG.md) |

## Tested with

The client and the server test this library against third-party implementations. See the compatibility matrices of
the [client](https://github.com/monindo/modbus-java-client/blob/main/docs/modbus/compatibility.md) and the
[server](https://github.com/monindo/modbus-java-server/blob/main/docs/modbus/compatibility.md).

## Build

You need JDK 21 or later and Maven 3.9 or later. Build this repository first. Then build modbus-java-client,
modbus-java-server and modbus-java-serial, in this order, side by side.

```bash
git clone https://github.com/monindo/modbus-java-common.git
cd modbus-java-common && mvn -B install
```

## Security

Plain Modbus has no authentication and no encryption. Modbus/TCP Security adds TLS with certificates on both sides.
The TLS settings permit only TLS 1.3 or 1.2 with forward-secret suites, and never fall back to plain Modbus. Use them,
or use Modbus on a segmented network behind a firewall. The project does not claim IEC 62443 compliance or
certification.

To report a vulnerability, read [SECURITY.md](SECURITY.md). To report a bug or ask for a feature, read
[CONTRIBUTING.md](CONTRIBUTING.md).

## Monindo protocol libraries

Monindo publishes open-source Java libraries for building and industrial automation protocols. They share one
design: Java 21 or later, no third-party runtime dependency in the core libraries, network writes refused by a server
until the application allows them, and tests against independent third-party implementations.

| Protocol | Shared layer | Client | Server | Other |
|---|---|---|---|---|
| BACnet | [bacnet-java-common](https://github.com/monindo/bacnet-java-common) | [bacnet-java-client](https://github.com/monindo/bacnet-java-client) | [bacnet-java-server](https://github.com/monindo/bacnet-java-server) | |
| EtherNet/IP and CIP | [ethip-java-common](https://github.com/monindo/ethip-java-common) | [ethip-java-client](https://github.com/monindo/ethip-java-client) | [ethip-java-server](https://github.com/monindo/ethip-java-server) | |
| Modbus | [modbus-java-common](https://github.com/monindo/modbus-java-common) | [modbus-java-client](https://github.com/monindo/modbus-java-client) | [modbus-java-server](https://github.com/monindo/modbus-java-server) | [modbus-java-serial](https://github.com/monindo/modbus-java-serial) (serial ports) |

## Licence

AGPL-3.0-only. See [LICENSE](LICENSE) and [NOTICE](NOTICE).

MODBUS is a registered trademark of Schneider Electric USA, Inc., used under licence by the Modbus Organization, Inc.
This project is not affiliated with or endorsed by them.
