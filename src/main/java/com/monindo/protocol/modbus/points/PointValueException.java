package com.monindo.protocol.modbus.points;

import java.util.Objects;

/**
 * A value cannot be written to a point. {@link #reason()} tells why, so that an application can give the message in the
 * language of its user. Nothing was sent.
 */
public final class PointValueException extends IllegalArgumentException {

    private static final long serialVersionUID = 1L;

    /** Why the value is refused. */
    public enum Reason {
        /** The type of the point does not take this kind of value: for example, a text for a number. */
        WRONG_KIND,
        /** The point stores an integer, and the value is not a multiple of its step. The library does not round. */
        NOT_EXACT,
        /** The value is outside the range of the type, or has more than 400 digits or decimals. */
        OUT_OF_RANGE,
        /** The text has more characters than the registers of the point hold. */
        TEXT_TOO_LONG,
        /** The text has a character that ISO-8859-1 does not have. */
        TEXT_NOT_ENCODABLE,
        /**
         * A client cannot write the point: its table is read only, it is a boolean that uses a whole register, it
         * is one bit of a register and the permission to use function 22 is off, or it has several registers and the
         * device is set as one without function 16.
         */
        NOT_WRITABLE
    }

    /** Why the value is refused. */
    private final Reason reason;

    /**
     * Creates the refusal.
     *
     * @param reason  why the value is refused
     * @param message a description for developers
     */
    public PointValueException(Reason reason, String message) {
        this(reason, message, null);
    }

    PointValueException(Reason reason, String message, Throwable cause) {
        super(message, cause);
        this.reason = Objects.requireNonNull(reason, "reason");
    }

    /**
     * Gives the reason.
     *
     * @return why the value is refused
     */
    public Reason reason() {
        return reason;
    }
}
