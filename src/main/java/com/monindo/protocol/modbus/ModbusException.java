package com.monindo.protocol.modbus;

import java.util.Optional;

/**
 * The base class of the failures that the Modbus libraries report. It is unchecked.
 *
 * <p>An asynchronous operation reports a failure through its stage. {@code join()} and {@code get()} wrap the failure
 * in a {@link java.util.concurrent.CompletionException} or an {@link java.util.concurrent.ExecutionException}: take
 * the cause. This method tells the failures apart:
 * {@snippet class=JavadocSnippetsTest region=explain-failure}
 *
 * <p>{@link #delivery()} tells if the request can have reached the device. After a failed write, use it to decide if
 * the write can be sent again.
 *
 * <p>A message never holds a secret, and holds at most a short hexadecimal prefix of the bytes of the peer.
 */
public abstract class ModbusException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /** If the request can have reached the device. */
    private final Delivery delivery;
    /** The name of the tolerance that accepts the fault, or {@code null}. */
    private final String tolerance;

    /**
     * Creates a failure that does not know if the request was sent: its delivery is {@link Delivery#UNKNOWN}.
     *
     * @param message the description, without secrets or raw peer data
     */
    protected ModbusException(String message) {
        this(message, Delivery.UNKNOWN, null);
    }

    /**
     * Creates a failure.
     *
     * @param message   the description, without secrets or raw peer data
     * @param delivery  if the request can have reached the device; {@code null} is {@link Delivery#UNKNOWN}
     * @param tolerance the name of the tolerance of the builder that accepts this fault, or {@code null} for none
     */
    protected ModbusException(String message, Delivery delivery, String tolerance) {
        super(message);
        this.delivery = delivery == null ? Delivery.UNKNOWN : delivery;
        this.tolerance = tolerance;
    }

    /**
     * Tells if the request can have reached the device.
     *
     * @return {@link Delivery#NOT_SENT} only if no byte of the request was sent, by any attempt
     */
    public Delivery delivery() {
        return delivery;
    }

    /**
     * Gives the name of the tolerance that accepts the fault, when strict mode refused it and a tolerance of the
     * builder exists.
     *
     * @return the name of the enum constant, for example {@code TRAILING_BYTES}, or empty
     */
    public Optional<String> tolerance() {
        return Optional.ofNullable(tolerance);
    }
}
