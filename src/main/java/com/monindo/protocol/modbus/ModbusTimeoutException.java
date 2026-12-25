package com.monindo.protocol.modbus;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * No answer arrived within the time limit of the request.
 *
 * <p>The request can have reached the device: a write can have been done. {@link #delivery()} tells if it was sent.
 * The client never sends a write again by itself.
 *
 * <p>{@link #received()} tells what arrived during the wait. On a serial line, it tells a device that is off (nothing
 * arrived) from a wiring fault or a wrong line setting.
 */
public final class ModbusTimeoutException extends ModbusException {

    private static final long serialVersionUID = 1L;

    /** What arrived during the wait. */
    private final EnumSet<Received> received;

    /**
     * Creates the failure. Its delivery is {@link Delivery#UNKNOWN}, and nothing arrived.
     *
     * @param message the description, without secrets or raw peer data
     */
    public ModbusTimeoutException(String message) {
        this(message, Delivery.UNKNOWN, Set.of(), null);
    }

    /**
     * Creates the failure of a request.
     *
     * @param message   the description, without secrets or raw peer data
     * @param delivery  if the request can have reached the device
     * @param received  what arrived during the wait; the constructor copies the set
     * @param tolerance the name of the tolerance of the builder that accepts what arrived, or {@code null} for none
     */
    public ModbusTimeoutException(String message, Delivery delivery, Set<Received> received, String tolerance) {
        super(message, delivery, tolerance);
        EnumSet<Received> copy = EnumSet.noneOf(Received.class);
        copy.addAll(received);
        this.received = copy;
    }

    /**
     * Gives what arrived while the request waited for its answer, in all its attempts.
     *
     * @return an unmodifiable set; empty if nothing arrived, or if the request was not sent
     */
    public Set<Received> received() {
        return Collections.unmodifiableSet(received);
    }
}
