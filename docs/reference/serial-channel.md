# Serial channel reference

Package `com.monindo.protocol.modbus.serial`.

## SerialChannel

A channel carries raw bytes. The client and the server find the frames.

| Method | Behaviour |
|---|---|
| `open(SerialSettings)` | opens the line |
| `read(buffer, offset, length, timeout)` | waits for bytes; returns 0 when none arrived in time |
| `write(byte[])` | sends all bytes |
| `drain()` | returns when the output buffer is empty; does nothing by default |
| `discardInput()` | drops the bytes that wait |
| `transmit(boolean)` | switches the direction of a half-duplex line; does nothing by default |
| `close()` | closes the line |

A channel that you write must obey `read` time limits. A `read` or `write` that does not return stops the line.

### Threads

- A method can block in native code. The client and the server never call it on a virtual thread.
- One platform thread for each line calls all methods but `close()`.
- `close()` can come from another thread while a `read` or a `write` waits. It must end that wait.

## SerialSettings

`SerialSettings.DEFAULT` is 19200 bit/s, 8 data bits, even parity, 1 stop bit.
`SerialSettings.of(baud, parity)` uses 2 stop bits without parity.

| Value | Range |
|---|---|
| baud rate | 110 to 4 000 000 |
| data bits | 7 or 8 |
| stop bits | 1 or 2 |

RTU needs 8 data bits. `ModbusClient.serial` and `ModbusServer.serial` refuse RTU with 7.

## Timing

The sender waits for the silence between two RTU frames before it sends.
The receiver does not measure the gaps between characters: an operating system does not report them reliably.
It finds RTU frames by their length and CRC.
A silence ends an incomplete frame. You set this silence in the client or server builder (default 50 ms).
Set it above the delays of your serial adapter.

At 110 bit/s, the longest RTU frame takes about 26 s. Set the time limits of the client above that.

## Frames over TCP and UDP

Serial gateways carry RTU or ASCII frames over a network. This is a vendor practice, not a part of the Modbus
standard. It has no authentication and no encryption.

| Class | Use |
|---|---|
| `SocketSerialChannel.connectTo(address, timeout)` | connects to a gateway over TCP |
| `SocketSerialChannel.over(socket)` | uses a connected socket |
| `UdpSerialChannel.to(address)` | sends datagrams to a gateway |
| `UdpSerialChannel.listen(address, senders)` | receives datagrams from accepted addresses and answers the last one |

An address filter does not authenticate a UDP sender, because a sender can use a false address.

One `discardInput()` drops at most 64 KiB over TCP and at most 64 datagrams over UDP. Thus a peer that does not stop
sending cannot hold the caller.
