package com.monindo.protocol.modbus.serial;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.net.SocketTimeoutException;
import java.time.Duration;
import java.util.Arrays;
import java.util.Objects;
import java.util.function.Predicate;

/**
 * Serial frames in UDP datagrams, as some serial gateways do. This is a practice of vendors, not a part of the Modbus
 * specifications. UDP has no connection, and a sender address is easy to forge: use it only inside a protected
 * network.
 *
 * <p>A master uses {@link #to(InetSocketAddress)}; a slave uses {@link #listen(InetSocketAddress, Predicate)}.
 */
public final class UdpSerialChannel implements SerialChannel {

    private static final int DATAGRAM_MAX = 1024;

    private final InetSocketAddress local;
    private final InetSocketAddress remote;
    private final Predicate<InetAddress> accept;
    private final byte[] pending = new byte[DATAGRAM_MAX];
    private volatile int pendingFrom;
    private volatile int pendingTo;
    private volatile DatagramSocket socket;
    private volatile SocketAddress replyTo;

    private UdpSerialChannel(InetSocketAddress local, InetSocketAddress remote, Predicate<InetAddress> accept) {
        this.local = local;
        this.remote = remote;
        this.accept = accept;
    }

    /**
     * Creates the channel of a master: it sends to one gateway and takes datagrams of that address only.
     *
     * @param remote the address and port of the gateway
     * @return the channel, not open yet
     */
    public static UdpSerialChannel to(InetSocketAddress remote) {
        Objects.requireNonNull(remote, "remote");
        return new UdpSerialChannel(null, remote, a -> true);
    }

    /**
     * Creates the channel of a slave: it listens and answers the sender of the last accepted datagram.
     *
     * @param local  the local address and port to bind; port 0 takes a free port, which {@link #localPort()} gives
     * @param accept tells which senders to take; the channel ignores the datagrams of the others
     * @return the channel, not open yet
     */
    public static UdpSerialChannel listen(InetSocketAddress local, Predicate<InetAddress> accept) {
        return new UdpSerialChannel(Objects.requireNonNull(local, "local"), null,
                Objects.requireNonNull(accept, "accept"));
    }

    @Override
    public void open(SerialSettings settings) throws IOException {
        DatagramSocket fresh = local == null ? new DatagramSocket() : new DatagramSocket(local);
        if (remote != null) {
            InetSocketAddress resolved = new InetSocketAddress(remote.getHostString(), remote.getPort());
            fresh.connect(resolved);
            replyTo = resolved;
        }
        socket = fresh;
    }

    /**
     * Gives the local port after {@link #open}.
     *
     * @return the port, or -1 before the channel is open
     */
    public int localPort() {
        DatagramSocket current = socket;
        return current == null ? -1 : current.getLocalPort();
    }

    @Override
    public int read(byte[] buffer, int offset, int length, Duration timeout) throws IOException {
        if (pendingFrom == pendingTo) {
            DatagramSocket current = opened();
            current.setSoTimeout(Math.toIntExact(Math.max(1, timeout.toMillis())));
            DatagramPacket packet = new DatagramPacket(pending, pending.length);
            try {
                current.receive(packet);
            } catch (SocketTimeoutException e) {
                return 0;
            }
            if (!accept.test(packet.getAddress())) {
                return 0;
            }
            replyTo = packet.getSocketAddress();
            pendingFrom = 0;
            pendingTo = packet.getLength();
        }
        int count = Math.min(length, pendingTo - pendingFrom);
        System.arraycopy(pending, pendingFrom, buffer, offset, count);
        pendingFrom += count;
        return count;
    }

    @Override
    public void write(byte[] data) throws IOException {
        SocketAddress target = replyTo;
        if (target == null) {
            throw new IOException("no peer to answer yet");
        }
        byte[] copy = Arrays.copyOf(data, data.length);
        opened().send(new DatagramPacket(copy, copy.length, target));
    }

    @Override
    public void discardInput() {
        pendingFrom = 0;
        pendingTo = 0;
    }

    @Override
    public void close() {
        DatagramSocket current = socket;
        if (current != null) {
            current.close();
        }
    }

    private DatagramSocket opened() throws IOException {
        DatagramSocket current = socket;
        if (current == null) {
            throw new IOException("channel not open");
        }
        return current;
    }
}
