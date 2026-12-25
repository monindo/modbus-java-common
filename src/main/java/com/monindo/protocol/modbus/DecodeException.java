package com.monindo.protocol.modbus;

import java.util.HexFormat;
import java.util.Objects;
import java.util.Optional;

/**
 * Received bytes are not a valid Modbus unit. This is the only exception that the decoders throw for bad input.
 *
 * <p>A client stage fails with it when the answer cannot be decoded: for example, its byte count does not agree with
 * its length, or its function code is not the one of the request. {@link #reason()} tells what is wrong. The message holds at most
 * {@value #HEX_PREFIX_BYTES} bytes of the input, in hexadecimal. {@link #delivery()} is {@link Delivery#ANSWERED}.
 */
public final class DecodeException extends ModbusException {

    private static final long serialVersionUID = 1L;

    /** The number of input bytes that the message can show. */
    public static final int HEX_PREFIX_BYTES = 16;

    /** Why the bytes are not valid. */
    public enum Reason {
        /** The input ends before the unit is complete. */
        TRUNCATED,
        /** Bytes remain after the end of the unit. */
        TRAILING_BYTES,
        /** The input is longer than the protocol permits. */
        TOO_LONG,
        /** A declared length does not agree with the content. */
        LENGTH_MISMATCH,
        /** A field holds a value that is not permitted. */
        ILLEGAL_VALUE,
        /** An address range is not permitted. */
        ILLEGAL_ADDRESS,
        /** The function code is not valid or is not the expected one. */
        UNEXPECTED_FUNCTION,
        /** The CRC or LRC is wrong. */
        BAD_CHECKSUM,
        /** A character of an ASCII frame is not permitted. */
        BAD_CHARACTER
    }

    /** Why the bytes are not valid. */
    private final Reason reason;
    /** The exception code that a server answers, or 0 for none. */
    private final int exceptionCode;
    /** The description, without the reason and the input. */
    private final String detail;

    private DecodeException(Reason reason, int exceptionCode, String detail, String message, String tolerance) {
        super(message, Delivery.ANSWERED, tolerance);
        this.detail = detail;
        this.reason = reason;
        this.exceptionCode = exceptionCode;
    }

    /**
     * Creates a decode failure.
     *
     * @param reason why the input is not valid
     * @param detail a fixed description, without peer data
     * @param input  the rejected input; only a short prefix goes into the message
     * @return the failure
     */
    public static DecodeException of(Reason reason, String detail, byte[] input) {
        return forRequest(reason, 0, detail, input);
    }

    /**
     * Creates a decode failure for a request that a server answers with an exception code.
     *
     * @param reason        why the input is not valid
     * @param exceptionCode the exception code to answer, or 0 for none
     * @param detail        a fixed description, without peer data
     * @param input         the rejected input; only a short prefix goes into the message
     * @return the failure
     */
    public static DecodeException forRequest(Reason reason, int exceptionCode, String detail, byte[] input) {
        return create(reason, exceptionCode, detail, input, null);
    }

    /**
     * Creates a decode failure that a tolerance of the builder accepts.
     *
     * @param reason    why the input is not valid
     * @param detail    a fixed description, without peer data
     * @param input     the rejected input; only a short prefix goes into the message
     * @param tolerance the name of the tolerance
     * @return the failure
     */
    public static DecodeException tolerable(Reason reason, String detail, byte[] input, String tolerance) {
        return create(reason, 0, detail, input, Objects.requireNonNull(tolerance, "tolerance"));
    }

    private static DecodeException create(Reason reason, int exceptionCode, String detail, byte[] input,
            String tolerance) {
        Objects.requireNonNull(reason, "reason");
        int shown = Math.min(input.length, HEX_PREFIX_BYTES);
        String hex = HexFormat.of().formatHex(input, 0, shown) + (shown < input.length ? "..." : "");
        Objects.requireNonNull(detail, "detail");
        return new DecodeException(reason, exceptionCode, detail,
                reason + ": " + detail + " (" + input.length + " bytes: " + hex + ")", tolerance);
    }

    /**
     * Gives the reason.
     *
     * @return why the input is not valid
     */
    public Reason reason() {
        return reason;
    }

    /**
     * Gives the description, as it was given to {@link #of} or {@link #forRequest}. The message holds it between the
     * reason and the input bytes.
     *
     * @return the description, without the reason and without input bytes
     */
    public String detail() {
        return detail;
    }

    /**
     * Gives the exception code that a server answers, when the input is a request that asks for an answer.
     *
     * @return the exception code, or empty
     */
    public Optional<ExceptionCode> exceptionCode() {
        return exceptionCode == 0 ? Optional.empty() : Optional.of(new ExceptionCode(exceptionCode));
    }
}
