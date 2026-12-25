package com.monindo.protocol.modbus.serial;

import java.io.Closeable;
import java.io.IOException;
import java.time.Duration;

/**
 * A serial line, or a byte stream that stands for one. The client and the server read and write bytes through this
 * interface; they do the RTU or ASCII framing themselves.
 *
 * <p>The client and the server take a {@code Supplier} of channels. They ask it for a new channel each time they
 * open the line, also after a failure, so give a supplier that creates a new channel on each call:
 * {@snippet :
 * ModbusClient client = ModbusClient.serial(() -> JSerialCommChannel.of("/dev/ttyUSB0"),
 *         SerialMode.RTU, SerialSettings.DEFAULT).build();
 * }
 *
 * <h2>Contract for implementations</h2>
 * <ul>
 *   <li>The library calls {@link #open} first, and calls it once.</li>
 *   <li>One thread of the library reads and writes. {@link #close()} can come from another thread: it must make a
 *       blocked {@link #read} return or throw.</li>
 *   <li>That thread is a platform thread, and so is the thread that calls {@link #close()}: the client and the server
 *       of a serial line never call a channel from a virtual thread. A channel can block in native code. Only the
 *       serial line waits then.</li>
 *   <li>{@link #read} waits at most the time limit for the first byte, then returns what is there.</li>
 *   <li>An {@link IOException} tells the library that the line failed. The library closes the channel. It asks the
 *       supplier for a new channel when it opens the line again. An unchecked exception has the same effect.</li>
 * </ul>
 */
public interface SerialChannel extends Closeable {

    /**
     * Opens and configures the line. The library calls it once, before any other method.
     *
     * @param settings the line settings; a channel over a network ignores them
     * @throws IOException if the line cannot be opened or configured
     */
    void open(SerialSettings settings) throws IOException;

    /**
     * Reads the bytes that are available. If none is available, waits for the first byte at most {@code timeout}.
     *
     * @param buffer  the target
     * @param offset  the first position to fill in {@code buffer}
     * @param length  the highest number of bytes to read, at least 1
     * @param timeout the longest wait for the first byte, at least 1 ms
     * @return the number of bytes read, or 0 if none arrived in time
     * @throws IOException if the line fails, ends or is closed
     */
    int read(byte[] buffer, int offset, int length, Duration timeout) throws IOException;

    /**
     * Writes all bytes. The method can return before the bytes left the device: see {@link #drain()}.
     *
     * @param data the bytes of one frame
     * @throws IOException if the line fails or is closed
     */
    void write(byte[] data) throws IOException;

    /**
     * Waits until the written bytes left the device. The library calls it after each frame, before it switches a
     * half-duplex line back to receive. The default does nothing: override it if {@link #write} returns early.
     *
     * @throws IOException if the line fails, or if the bytes do not leave in a reasonable time
     */
    default void drain() throws IOException {
    }

    /**
     * Drops received bytes that nobody read. A master calls it before it sends a request, so that a late reply to an
     * earlier request is not taken for the new answer.
     *
     * @throws IOException if the line fails
     */
    void discardInput() throws IOException;

    /**
     * Switches the direction of a half-duplex line, for example a two-wire RS-485 line. The library calls it with
     * {@code true} before a write and with {@code false} after {@link #drain()}. The default does nothing: keep it
     * for a line that switches by itself.
     *
     * @param transmit {@code true} before a write, {@code false} after it
     * @throws IOException if the line fails
     */
    default void transmit(boolean transmit) throws IOException {
    }
}
