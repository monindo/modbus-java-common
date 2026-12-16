package com.monindo.protocol.modbus.serial;

import java.io.Closeable;
import java.io.IOException;
import java.time.Duration;

/**
 * A serial line, or a byte stream that stands for one. The library owns the framing. One thread of the library reads
 * and writes; {@link #close()} can come from another thread and must make a blocked read return.
 */
public interface SerialChannel extends Closeable {

    /**
     * Opens and configures the line. The library calls it before any other method.
     *
     * @param settings the line settings; a channel over a network ignores them
     * @throws IOException if the line cannot be opened
     */
    void open(SerialSettings settings) throws IOException;

    /**
     * Reads bytes.
     *
     * @param buffer  the target
     * @param offset  the first position
     * @param length  the highest number of bytes, at least 1
     * @param timeout the longest wait for the first byte, at least 1 ms
     * @return the number of bytes, or 0 if none arrived in time
     * @throws IOException if the line fails or ends
     */
    int read(byte[] buffer, int offset, int length, Duration timeout) throws IOException;

    /**
     * Writes all bytes.
     *
     * @param data the bytes
     * @throws IOException if the line fails
     */
    void write(byte[] data) throws IOException;

    /**
     * Waits until the written bytes left the device.
     *
     * @throws IOException if the line fails
     */
    default void drain() throws IOException {
    }

    /**
     * Drops received bytes that nobody read.
     *
     * @throws IOException if the line fails
     */
    void discardInput() throws IOException;

    /**
     * Switches the direction of a half-duplex line. An adapter that does this itself keeps this method empty.
     *
     * @param transmit {@code true} before a write, {@code false} after it
     * @throws IOException if the line fails
     */
    default void transmit(boolean transmit) throws IOException {
    }
}
