package com.monindo.protocol.modbus.transport;

import com.monindo.protocol.modbus.DiagnosticEvent;
import com.monindo.protocol.modbus.Received;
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
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.locks.LockSupport;

/**
 * Frames on a serial channel: sends with the silence between frames, and finds received frames. One thread uses it.
 *
 * <p>The silence that ends an RTU frame is a setting, because user-space software often cannot see gaps of a few
 * character times. An incomplete frame is discarded after that silence. An incomplete ASCII frame is discarded after
 * the longer time between two characters.
 *
 * <p>With a local echo, the line gives back what this side sends. The link compares the received bytes with the sent
 * frame and drops them when they are equal. Bytes that are not equal go to the decoder.
 */
public final class SerialLink {

    private final SerialChannel channel;
    private final SerialMode mode;
    private final long beforeSendNanos;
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
    private final boolean echo;
    /** The frame whose echo has not come yet, or {@code null}, and how many of its bytes came. */
    private byte[] expected;
    private int matched;
    /** The unit that the caller waits for, or {@code null}. */
    private UnitId awaited;
    private long wrongChecksBefore;
    private long invalidBefore;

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
        this(channel, mode, settings, direction, silence, asciiGap, Duration.ZERO, false, events);
    }

    /**
     * Creates the link. The caller opens and closes the channel.
     *
     * @param channel    the line
     * @param mode       RTU or ASCII
     * @param settings   the line settings
     * @param direction  what the line brings in
     * @param silence    the silence that ends an incomplete RTU frame
     * @param asciiGap   the longest time between two ASCII characters
     * @param beforeSend the shortest silence before a frame that this side sends; RTU never uses less than t3.5
     * @param echo       if the line gives back what this side sends
     * @param events     the counters
     */
    public SerialLink(SerialChannel channel, SerialMode mode, SerialSettings settings,
            RtuDecoder.Direction direction, Duration silence, Duration asciiGap, Duration beforeSend, boolean echo,
            Events events) {
        this(channel, mode, settings, new RtuDecoder(direction), silence, asciiGap, beforeSend, echo, events);
    }

    /**
     * Creates the link of a slave. The caller opens and closes the channel. Other slaves can share the line: the link
     * does not take their responses for requests.
     *
     * @param channel  the line
     * @param mode     RTU or ASCII
     * @param settings the line settings
     * @param units    the slave addresses of this side, 1 to 247
     * @param silence  the silence that ends an incomplete RTU frame
     * @param asciiGap the longest time between two ASCII characters
     * @param events   the counters
     * @throws IllegalArgumentException if a unit is not a slave address
     */
    public SerialLink(SerialChannel channel, SerialMode mode, SerialSettings settings, Set<UnitId> units,
            Duration silence, Duration asciiGap, Events events) {
        this(channel, mode, settings, RtuDecoder.ofSlave(units), silence, asciiGap, Duration.ZERO, false, events);
    }

    private SerialLink(SerialChannel channel, SerialMode mode, SerialSettings settings, RtuDecoder rtu,
            Duration silence, Duration asciiGap, Duration beforeSend, boolean echo, Events events) {
        long frameDelayNanos = settings.interFrameDelay().toNanos();
        this.channel = channel;
        this.mode = mode;
        this.beforeSendNanos = Math.max(beforeSend.toNanos(), mode == SerialMode.RTU ? frameDelayNanos : 0);
        this.echo = echo;
        this.silenceNanos = Math.max(silence.toNanos(), frameDelayNanos);
        this.asciiGapNanos = asciiGap.toNanos();
        this.rtu = rtu;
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
        awaitSilence();
        write(address, pdu);
    }

    /**
     * Waits until the line was silent long enough for a new frame. Nothing is sent.
     *
     * @throws IOException if the thread is interrupted
     */
    public void awaitSilence() throws IOException {
        for (long wait = lastActivity + beforeSendNanos - System.nanoTime(); wait > 0;
                wait = lastActivity + beforeSendNanos - System.nanoTime()) {
            LockSupport.parkNanos(wait);
            if (Thread.currentThread().isInterrupted()) {
                throw new IOException("interrupted");
            }
        }
    }

    /**
     * Sends one frame now. The caller called {@link #awaitSilence()}.
     *
     * @param address the slave address
     * @param pdu     the PDU
     * @throws IOException if the line fails
     */
    public void write(UnitId address, byte[] pdu) throws IOException {
        byte[] frame = mode == SerialMode.RTU ? RtuFramer.encode(address, pdu)
                : AsciiFramer.encode(address, pdu, delimiter);
        expected = echo ? frame : null;
        matched = 0;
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
        expected = null;
        matched = 0;
        rtu.reset();
        ascii.reset();
        report();
        wrongChecksBefore = wrongChecks();
        invalidBefore = invalid();
    }

    /**
     * Names the unit that the caller waits for: the events about bad frames name it.
     *
     * @param unit the unit, or {@code null} for none
     */
    public void awaiting(UnitId unit) {
        this.awaited = unit;
    }

    /**
     * Tells what the line brought since the last {@link #flush()}, apart from valid frames.
     *
     * @return {@link Received#WRONG_CHECK}, {@link Received#INVALID_BYTES}, both or none
     */
    public Set<Received> received() {
        Set<Received> received = EnumSet.noneOf(Received.class);
        boolean wrong = wrongChecks() > wrongChecksBefore;
        if (wrong) {
            received.add(Received.WRONG_CHECK);
        }
        // The rest of an RTU frame with a wrong CRC is discarded byte by byte: these bytes say nothing more.
        if (invalid() > invalidBefore && !(wrong && mode == SerialMode.RTU)) {
            received.add(Received.INVALID_BYTES);
        }
        return received;
    }

    private long wrongChecks() {
        return rtu.wrongChecks() + ascii.wrongChecks();
    }

    private long invalid() {
        return rtu.discardedBytes() + rtu.buffered() + ascii.errors() - ascii.wrongChecks() + ascii.noise()
                + (ascii.inFrame() ? 1 : 0);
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
        boolean pending = matched > 0 || (mode == SerialMode.RTU ? rtu.buffered() > 0 : ascii.inFrame());
        long limit = pending ? Math.min(wait.toNanos(), gap) : wait.toNanos();
        int count = channel.read(buffer, 0, buffer.length, Duration.ofNanos(Math.max(1_000_000, limit)));
        long now = System.nanoTime();
        List<SerialFrame> frames = List.of();
        if (count > 0) {
            lastActivity = now;
            frames = withoutEcho(count);
        } else if (pending && now - lastActivity >= gap) {
            if (matched > 0) {
                // The echo is cut: its start is noise.
                giveUpEcho();
            }
            if (mode == SerialMode.RTU) {
                frames = rtu.endOfFrame();
            } else {
                ascii.reset();
            }
        }
        report();
        return frames;
    }

    /** Gives the first {@code count} bytes of the buffer to the decoder, without the echo of the last frame sent. */
    private List<SerialFrame> withoutEcho(int count) {
        int from = 0;
        List<SerialFrame> early = List.of();
        while (expected != null && from < count) {
            if (buffer[from] != expected[matched]) {
                early = giveUpEcho();
            } else {
                from++;
                if (++matched == expected.length) {
                    expected = null;
                    matched = 0;
                }
            }
        }
        List<SerialFrame> frames = accept(buffer, from, count - from);
        if (early.isEmpty()) {
            return frames;
        }
        List<SerialFrame> all = new ArrayList<>(early);
        all.addAll(frames);
        return all;
    }

    /** What came is not the echo: the decoder gets the bytes that looked like one. */
    private List<SerialFrame> giveUpEcho() {
        byte[] sent = expected;
        int count = matched;
        expected = null;
        matched = 0;
        return accept(sent, 0, count);
    }

    private List<SerialFrame> accept(byte[] data, int from, int count) {
        return mode == SerialMode.RTU ? rtu.accept(data, from, count) : ascii.accept(data, from, count);
    }

    /**
     * Counts the frames of this link that were discarded for a wrong check or a bad character.
     *
     * @return the number since the link was created, up to the last {@link #poll} or {@link #flush}
     */
    public long checksumErrors() {
        return reportedChecksum;
    }

    /**
     * Counts the RTU responses of other slaves that passed on the line of a slave. {@link #poll} does not give them.
     *
     * @return the number since the link was created
     */
    public long passedResponses() {
        return rtu.passedResponses();
    }

    private void report() {
        long checksum = rtu.checksumErrors() + ascii.errors();
        long discarded = rtu.discardedBytes();
        if (checksum != reportedChecksum) {
            events.emit(DiagnosticEvent.Type.MALFORMED_FRAME, awaited, "serial",
                    "serial frame discarded");
        }
        events.serial(checksum - reportedChecksum, discarded - reportedDiscarded);
        reportedChecksum = checksum;
        reportedDiscarded = discarded;
    }
}
