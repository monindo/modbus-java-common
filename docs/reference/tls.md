# TLS reference

`com.monindo.protocol.modbus.tls.ModbusTls` holds the settings of Modbus/TCP Security for a client or a server.
The TLS implementation is the one of the Java platform.

## Settings

| Builder method | Meaning |
|---|---|
| `identity(KeyStore, char[])` | own key and certificate chain; required |
| `trust(KeyStore)` | certificate authorities that sign the peers; required |
| `verifyHostname(boolean)` | the client compares the server name with its certificate; default `true` |

The builder copies the password and erases its copy in `build()`. Erase your own array.

## What is used

| Item | Value |
|---|---|
| Protocol versions | TLS 1.3 and TLS 1.2 |
| Cipher suites | forward-secret suites with authenticated encryption only |
| Client certificate | always required by the server |
| Default port | 802 |

There is no fallback to plain Modbus.

## Roles

A client certificate can carry one role in the extension `1.3.6.1.4.1.50316.802.1`, as a UTF-8 string.
The server gives the role to its request policies. A certificate without the extension has no role.
A certificate with a malformed extension is refused.

## Limits of the platform

- The library does not check certificate revocation. See the next section.
- The Java runtime disables suites without encryption. The library does not offer them.
- A server grants a client that requests a Maximum Fragment Length. The client of the library does not request it.
- A connection that is open stays open after its certificate expires.

## Revocation in the Java runtime

Set these system properties when the Java runtime starts. They apply to the whole runtime.

| Property | Value |
|---|---|
| `com.sun.net.ssl.checkRevocation` | `true` |
| `com.sun.security.enableCRLDP` | `true` |

Each certificate must name the address of its revocation list (CRL distribution point). The runtime reads the list
from that address, for server and client certificates. It refuses a revoked certificate. It also refuses the
certificate when it cannot read the list.
