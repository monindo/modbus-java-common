package com.monindo.protocol.modbus.support;

import com.monindo.protocol.modbus.serial.SerialChannel;
import com.monindo.protocol.modbus.serial.SerialSettings;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/** One end of a serial line in memory. */
public final class PipeChannel implements SerialChannel {

    private static final byte[] END = new byte[0];

    private final BlockingQueue<byte[]> in;
    private final BlockingQueue<byte[]> out;
    private byte[] rest = END;
    private int at;
    private volatile boolean closed;
    public volatile boolean failOpen;
    public volatile boolean failWrite;
    public final List<Boolean> directions = new ArrayList<>();

    private PipeChannel(BlockingQueue<byte[]> in, BlockingQueue<byte[]> out) {
        this.in = in;
        this.out = out;
    }

    /** Gives the two ends. */
    public static PipeChannel[] pair() {
        BlockingQueue<byte[]> a = new LinkedBlockingQueue<>();
        BlockingQueue<byte[]> b = new LinkedBlockingQueue<>();
        return new PipeChannel[] {new PipeChannel(a, b), new PipeChannel(b, a)};
    }

    @Override
    public void open(SerialSettings settings) throws IOException {
        if (failOpen) {
            throw new IOException("scripted open failure");
        }
        closed = false;
    }

    @Override
    public int read(byte[] buffer, int offset, int length, Duration timeout) throws IOException {
        if (closed) {
            throw new IOException("closed");
        }
        if (at == rest.length) {
            try {
                byte[] next = in.poll(timeout.toNanos(), TimeUnit.NANOSECONDS);
                if (next == null) {
                    return 0;
                }
                if (next == END) {
                    throw new IOException("line ended");
                }
                rest = next;
                at = 0;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("interrupted", e);
            }
        }
        int count = Math.min(length, rest.length - at);
        System.arraycopy(rest, at, buffer, offset, count);
        at += count;
        return count;
    }

    @Override
    public void write(byte[] data) throws IOException {
        if (closed || failWrite) {
            throw new IOException("cannot write");
        }
        out.add(data.clone());
    }

    @Override
    public void discardInput() {
        in.removeIf(b -> b != END);
        at = rest.length;
    }

    @Override
    public void transmit(boolean transmit) {
        directions.add(transmit);
    }

    /** Ends the line for the reader of this end. */
    public void fail() {
        in.add(END);
    }

    @Override
    public void close() {
        closed = true;
        in.add(END);
    }
}
