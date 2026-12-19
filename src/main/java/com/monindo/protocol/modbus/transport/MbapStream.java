package com.monindo.protocol.modbus.transport;

import com.monindo.protocol.modbus.codec.Limits;
import com.monindo.protocol.modbus.codec.Mbap;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.time.Duration;
import java.util.Arrays;

/**
 * Reads Modbus TCP units from a socket, whatever the segments are. It waits at most {@code idle} for the first byte
 * of a unit, and then the whole unit must arrive within {@code receive}.
 */
public final class MbapStream {

    private final Socket socket;
    private final InputStream in;
    private final Duration idle;
    private final Duration receive;
    private final byte[] buffer = new byte[Limits.TCP_ADU_MAX];

    /**
     * Creates the reader.
     *
     * @param socket  the connected socket
     * @param idle    the longest silence between units, or zero for no limit
     * @param receive the longest time for one unit
     * @throws IOException if the socket gives no input stream
     */
    public MbapStream(Socket socket, Duration idle, Duration receive) throws IOException {
        this.socket = socket;
        this.in = socket.getInputStream();
        this.idle = idle;
        this.receive = receive;
    }

    /**
     * Reads the next unit.
     *
     * @return the unit, or {@code null} if the peer closed the connection between two units
     * @throws com.monindo.protocol.modbus.DecodeException if the length field is impossible: the stream is then lost
     * @throws IOException if the connection fails or a time limit expires
     */
    public Mbap.Frame next() throws IOException {
        socket.setSoTimeout(Math.toIntExact(idle.toMillis()));
        int first = in.read(buffer, 0, Limits.MBAP_HEADER);
        if (first < 0) {
            return null;
        }
        long deadline = System.nanoTime() + receive.toNanos();
        fill(first, Limits.MBAP_HEADER, deadline);
        Mbap.Header header = Mbap.decodeHeader(buffer);
        int total = Limits.MBAP_HEADER + header.pduLength();
        fill(Limits.MBAP_HEADER, total, deadline);
        return Mbap.decode(Arrays.copyOf(buffer, total));
    }

    /**
     * Gives the header of the last unit, for an anomaly report after {@link #next()} refused its length.
     *
     * @return a copy of the {@value Limits#MBAP_HEADER} header bytes
     */
    public byte[] header() {
        return Arrays.copyOf(buffer, Limits.MBAP_HEADER);
    }

    private void fill(int from, int to, long deadline) throws IOException {
        int at = from;
        while (at < to) {
            long left = (deadline - System.nanoTime()) / 1_000_000;
            if (left <= 0) {
                throw new SocketTimeoutException("unit not complete in time");
            }
            socket.setSoTimeout(Math.toIntExact(left));
            int count = in.read(buffer, at, to - at);
            if (count < 0) {
                throw new EOFException("connection closed inside a unit");
            }
            at += count;
        }
    }
}
