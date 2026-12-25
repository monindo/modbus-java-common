package com.monindo.protocol.modbus.serial;

import java.time.Duration;
import java.util.Objects;

/**
 * The settings of a serial line: speed, data bits, parity and stop bits. All devices on one line use the same
 * settings. RTU needs 8 data bits; ASCII usually has 7. A line with 5 or 6 data bits cannot carry Modbus.
 *
 * {@snippet class=JavadocSnippetsTest region=serial-settings}
 *
 * <p>The settings also give the silences that delimit RTU frames, from section 2.5.1.1 of the serial line
 * specification.
 *
 * @param baudRate the speed in bits per second, 110 to 4000000
 * @param dataBits 7 or 8
 * @param parity   the parity
 * @param stopBits 1 or 2
 * @spec https://www.modbus.org/file/secure/modbusoverserial.pdf
 *       MODBUS over Serial Line Specification and Implementation Guide V1.02
 */
public record SerialSettings(int baudRate, int dataBits, Parity parity, int stopBits) {

    /** The default of the specification: 19200 baud, 8 data bits, even parity, 1 stop bit. */
    public static final SerialSettings DEFAULT = new SerialSettings(19200, 8, Parity.EVEN, 1);

    /**
     * Creates settings.
     *
     * @param baudRate 110 to 4000000
     * @param dataBits 7 or 8
     * @param parity   the parity
     * @param stopBits 1 or 2
     * @throws IllegalArgumentException if a value is out of range
     */
    public SerialSettings {
        Objects.requireNonNull(parity, "parity");
        if (baudRate < 110 || baudRate > 4_000_000 || dataBits < 7 || dataBits > 8 || stopBits < 1 || stopBits > 2) {
            throw new IllegalArgumentException("serial setting out of range");
        }
    }

    /**
     * Gives the settings of a line with a speed and a parity, and the stop bits that the specification asks for: 1
     * with a parity bit, 2 without.
     *
     * @param baudRate the speed in bits per second, 110 to 4000000
     * @param parity   the parity
     * @return the settings, with 8 data bits
     * @throws IllegalArgumentException if the speed is out of range
     */
    public static SerialSettings of(int baudRate, Parity parity) {
        return new SerialSettings(baudRate, 8, parity, parity == Parity.NONE ? 2 : 1);
    }

    /**
     * Gives the time to send one character on the line: its start bit, data bits, parity bit and stop bits.
     *
     * @return the time, rounded down to the nanosecond
     */
    public Duration characterTime() {
        int bits = 1 + dataBits + (parity == Parity.NONE ? 0 : 1) + stopBits;
        return Duration.ofNanos(1_000_000_000L * bits / baudRate);
    }

    /**
     * Gives the longest silence inside an RTU frame (t1.5): 1.5 character times. Above 19200 baud, the
     * specification sets it to 750 µs.
     *
     * @return the time
     */
    public Duration interCharacterTimeout() {
        return baudRate > 19200 ? Duration.ofNanos(750_000) : characterTime().multipliedBy(3).dividedBy(2);
    }

    /**
     * Gives the shortest silence between two RTU frames (t3.5): 3.5 character times. Above 19200 baud, the
     * specification sets it to 1.75 ms.
     *
     * @return the time
     */
    public Duration interFrameDelay() {
        return baudRate > 19200 ? Duration.ofNanos(1_750_000) : characterTime().multipliedBy(7).dividedBy(2);
    }
}
