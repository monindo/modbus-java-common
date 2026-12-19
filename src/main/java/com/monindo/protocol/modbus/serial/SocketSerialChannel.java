package com.monindo.protocol.modbus.serial;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.time.Duration;
import java.util.Objects;

/**
 * Serial frames over a TCP connection, as many serial gateways do. This is a common practice of vendors, not a part
 * of the Modbus specifications. It has no authentication and no encryption: use it only inside a protected network.
 *
 * <p>The frames are RTU or ASCII frames, with their CRC or LRC, not Modbus TCP. Use this channel when the gateway
 * manual says "RTU over TCP" or "transparent" mode. Use Modbus TCP when the gateway translates Modbus TCP to the
 * serial line.
 *
 * {@snippet :
 * InetSocketAddress gateway = new InetSocketAddress("192.0.2.20", 4001);
 * ModbusClient client = ModbusClient.serial(() -> SocketSerialChannel.connectTo(gateway, Duration.ofSeconds(3)),
 *         SerialMode.RTU, SerialSettings.DEFAULT).build();
 * }
 */
public final class SocketSerialChannel implements SerialChannel {

    private final InetSocketAddress remote;
    private final Duration connectTimeout;
    private volatile Socket socket;
    private volatile boolean closed;

    private SocketSerialChannel(InetSocketAddress remote, Duration connectTimeout, Socket socket) {
        this.remote = remote;
        this.connectTimeout = connectTimeout;
        this.socket = socket;
    }

    /**
     * Creates a channel that connects when it opens. It resolves the host name of the gateway each time it opens.
     *
     * @param remote         the address and port of the gateway
     * @param connectTimeout the longest wait for the connection
     * @return the channel, not open yet
     */
    public static SocketSerialChannel connectTo(InetSocketAddress remote, Duration connectTimeout) {
        return new SocketSerialChannel(Objects.requireNonNull(remote, "remote"),
                Objects.requireNonNull(connectTimeout, "connectTimeout"), null);
    }

    /**
     * Creates a channel over a socket that is already connected, for example a socket that a server accepted.
     *
     * @param socket the socket; {@link #close()} closes it
     * @return the channel
     */
    public static SocketSerialChannel over(Socket socket) {
        return new SocketSerialChannel(null, Duration.ZERO, Objects.requireNonNull(socket, "socket"));
    }

    @Override
    public void open(SerialSettings settings) throws IOException {
        if (closed) {
            throw new IOException("channel closed");
        }
        if (remote != null) {
            Socket fresh = new Socket();
            try {
                fresh.setTcpNoDelay(true);
                fresh.setKeepAlive(true);
                fresh.connect(new InetSocketAddress(remote.getHostString(), remote.getPort()),
                        Math.toIntExact(connectTimeout.toMillis()));
            } catch (IOException e) {
                fresh.close();
                throw e;
            }
            socket = fresh;
            if (closed) {
                fresh.close();
                throw new IOException("channel closed");
            }
        }
    }

    @Override
    public int read(byte[] buffer, int offset, int length, Duration timeout) throws IOException {
        Socket current = connected();
        current.setSoTimeout(Math.toIntExact(Math.max(1, timeout.toMillis())));
        InputStream in = current.getInputStream();
        try {
            int count = in.read(buffer, offset, length);
            if (count < 0) {
                throw new IOException("connection closed by the peer");
            }
            return count;
        } catch (SocketTimeoutException e) {
            return 0;
        }
    }

    @Override
    public void write(byte[] data) throws IOException {
        Socket current = connected();
        current.getOutputStream().write(data);
        current.getOutputStream().flush();
    }

    @Override
    public void discardInput() throws IOException {
        InputStream in = connected().getInputStream();
        byte[] sink = new byte[256];
        for (int left = in.available(); left > 0; left = in.available()) {
            if (in.read(sink, 0, Math.min(left, sink.length)) < 0) {
                return;
            }
        }
    }

    @Override
    public void close() throws IOException {
        closed = true;
        Socket current = socket;
        if (current != null) {
            current.close();
        }
    }

    private Socket connected() throws IOException {
        Socket current = socket;
        if (current == null) {
            throw new IOException("channel not open");
        }
        return current;
    }
}
