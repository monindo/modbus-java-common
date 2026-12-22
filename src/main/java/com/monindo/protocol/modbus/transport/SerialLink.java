package com.monindo.protocol.modbus.transport;

import com.monindo.protocol.modbus.DiagnosticEvent;
import com.monindo.protocol.modbus.UnitId;
import com.monindo.protocol.modbus.codec.AsciiDecoder;
import com.monindo.protocol.modbus.codec.AsciiFramer;
import com.monindo.protocol.modbus.codec.RtuDecoder;
import com.monindo.protocol.modbus.codec.RtuFramer;
import com.monindo.protocol.modbus.codec.SerialFrame;
import com.monindo.protocol.modbus.serial.SerialChannel;
import com.monindo.protocol.modbus.serial.SerialMode;
import com.monindo.protocol.modbus.serial.SerialSettings;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.locks.LockSupport;

/**
 * Frames on a serial channel: sends with the silence between frames, and finds received frames. One thread uses it.
 *
 * <p>The silence that ends an RTU frame is a setting, because user-space software often cannot see gaps of a few
 * character times. An incomplete frame is discarded after that silence. An incomplete ASCII frame is discarded after
 * the longer time between two characters.
 */
public final class SerialLink {

    private final SerialChannel channel;
    private final SerialMode mode;
    private final long frameDelayNanos;
    private final long silenceNanos;
    private final long asciiGapNanos;
    private final RtuDecoder rtu;
    private final AsciiDecoder ascii = new AsciiDecoder();
    private final byte[] buffer = new byte[256];
    private final Events events;
    private long lastActivity = System.nanoTime() - 1_000_000_000L;
    private long reportedChecksum;
    private long reportedDiscarded;
    private int delimiter = '\n';

    /**
     * Creates the link. The caller opens and closes the channel.
     *
     * @param channel   the line
     * @param mode      RTU or ASCII
     * @param settings  the line settings
     * @param direction what the line brings in
     * @param silence   the silence that ends an incomplete RTU frame
     * @param asciiGap  the longest time between two ASCII characters
     * @param events    the counters
     */
    public SerialLink(SerialChannel channel, SerialMode mode, SerialSettings settings,
            RtuDecoder.Direction direction, Duration silence, Duration asciiGap, Events events) {
        this.channel = channel;
        this.mode = mode;
        this.frameDelayNanos = settings.interFrameDelay().toNanos();
        this.silenceNanos = Math.max(silence.toNanos(), frameDelayNanos);
        this.asciiGapNanos = asciiGap.toNanos();
        this.rtu = new RtuDecoder(direction);
        this.events = events;
    }

    /**
     * Sets the character that ends an ASCII frame (diagnostics sub-function 03).
     *
     * @param delimiter the character, 0 to 255
     */
    public void asciiDelimiter(int delimiter) {
        ascii.endDelimiter(delimiter);
        this.delimiter = delimiter;
    }

    /**
     * Sends one frame, after the silence that separates RTU frames.
     *
     * @param address the slave address
     * @param pdu     the PDU
     * @throws IOException if the line fails or the thread is interrupted
     */
    public void send(UnitId address, byte[] pdu) throws IOException {
        byte[] frame = mode == SerialMode.RTU ? RtuFramer.encode(address, pdu) : AsciiFramer.encode(address, pdu, delimiter);
        for (long wait = lastActivity + frameDelayNanos - System.nanoTime(); wait > 0 && mode == SerialMode.RTU;
                wait = lastActivity + frameDelayNanos - System.nanoTime()) {
            LockSupport.parkNanos(wait);
            if (Thread.currentThread().isInterrupted()) {
                throw new IOException("interrupted");
            }
        }
        channel.transmit(true);
        try {
            channel.write(frame);
            channel.drain();
        } finally {
            channel.transmit(false);
            lastActivity = System.nanoTime();
        }
    }

    /**
     * Drops what was received and not read, before a master sends a request.
     *
     * @throws IOException if the line fails
     */
    public void flush() throws IOException {
        channel.discardInput();
        rtu.reset();
        ascii.reset();
        report();
    }

    /**
     * Reads once and gives the frames that are now complete.
     *
     * @param wait the longest wait for bytes
     * @return the frames, often none
     * @throws IOException if the line fails or ends
     */
    public List<SerialFrame> poll(Duration wait) throws IOException {
        long gap = mode == SerialMode.RTU ? silenceNanos : asciiGapNanos;
        boolean pending = mode == SerialMode.RTU ? rtu.buffered() > 0 : ascii.inFrame();
        long limit = pending ? Math.min(wait.toNanos(), gap) : wait.toNanos();
        int count = channel.read(buffer, 0, buffer.length, Duration.ofNanos(Math.max(1_000_000, limit)));
        long now = System.nanoTime();
        List<SerialFrame> frames = List.of();
        if (count > 0) {
            lastActivity = now;
            frames = mode == SerialMode.RTU ? rtu.accept(buffer, 0, count) : ascii.accept(buffer, 0, count);
        } else if (pending && now - lastActivity >= gap) {
            if (mode == SerialMode.RTU) {
                frames = rtu.endOfFrame();
            } else {
                ascii.reset();
            }
        }
        report();
        return frames;
    }

    /**
     * Counts the frames of this link that were discarded for a wrong check or a bad character.
     *
     * @return the number since the link was created, up to the last {@link #poll} or {@link #flush}
     */
    public long checksumErrors() {
        return reportedChecksum;
    }

    private void report() {
        long checksum = rtu.checksumErrors() + ascii.errors();
        long discarded = rtu.discardedBytes();
        if (checksum != reportedChecksum) {
            events.emit(DiagnosticEvent.Type.MALFORMED_FRAME, "serial",
                    "serial frame discarded");
        }
        events.serial(checksum - reportedChecksum, discarded - reportedDiscarded);
        reportedChecksum = checksum;
        reportedDiscarded = discarded;
    }
}
