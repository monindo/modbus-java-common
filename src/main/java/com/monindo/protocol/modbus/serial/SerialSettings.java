package com.monindo.protocol.modbus.serial;

import java.time.Duration;
import java.util.Objects;

/**
 * The line settings.
 *
 * @param baudRate 300 to 4000000
 * @param dataBits 7 or 8
 * @param parity   the parity
 * @param stopBits 1 or 2
 */
public record SerialSettings(int baudRate, int dataBits, Parity parity, int stopBits) {

    /** 19200 baud, 8 data bits, even parity, 1 stop bit. */
    public static final SerialSettings DEFAULT = new SerialSettings(19200, 8, Parity.EVEN, 1);

    /**
     * Validates the settings.
     *
     * @param baudRate 300 to 4000000
     * @param dataBits 7 or 8
     * @param parity   the parity
     * @param stopBits 1 or 2
     */
    public SerialSettings {
        Objects.requireNonNull(parity, "parity");
        if (baudRate < 300 || baudRate > 4_000_000 || dataBits < 7 || dataBits > 8 || stopBits < 1 || stopBits > 2) {
            throw new IllegalArgumentException("serial setting out of range");
        }
    }

    /**
     * Gives the settings of a line with a speed and a parity, with the stop bits of the standard.
     *
     * @param baudRate the speed
     * @param parity   the parity
     * @return the settings, with 8 data bits
     */
    public static SerialSettings of(int baudRate, Parity parity) {
        return new SerialSettings(baudRate, 8, parity, parity == Parity.NONE ? 2 : 1);
    }

    /**
     * Gives the time of one character on the line.
     *
     * @return start, data, parity and stop bits
     */
    public Duration characterTime() {
        int bits = 1 + dataBits + (parity == Parity.NONE ? 0 : 1) + stopBits;
        return Duration.ofNanos(1_000_000_000L * bits / baudRate);
    }

    /**
     * Gives the longest silence inside an RTU frame (t1.5). Above 19200 baud the standard fixes it.
     *
     * @return the time
     */
    public Duration interCharacterTimeout() {
        return baudRate > 19200 ? Duration.ofNanos(750_000) : characterTime().multipliedBy(3).dividedBy(2);
    }

    /**
     * Gives the shortest silence between two RTU frames (t3.5). Above 19200 baud the standard fixes it.
     *
     * @return the time
     */
    public Duration interFrameDelay() {
        return baudRate > 19200 ? Duration.ofNanos(1_750_000) : characterTime().multipliedBy(7).dividedBy(2);
    }
}
