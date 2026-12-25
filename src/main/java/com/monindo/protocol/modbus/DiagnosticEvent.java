package com.monindo.protocol.modbus;

import java.util.Objects;
import java.util.Optional;

/**
 * Something that a client or a server observed: a connection change, a time-out, a refusal or a fault of the peer.
 * A {@link DiagnosticListener} receives the events, and {@link Statistics} counts them by type.
 *
 * <p>The detail is for people, not for programs: its text can change between versions. It never holds a key, a
 * password or more than a short hexadecimal prefix of the bytes of the peer.
 *
 * @param type   what happened
 * @param peer   the other side, for example an address and a port, or an empty string
 * @param detail a description for people
 * @param unit   the unit that the event is about, or empty when it is about none, such as a connection change
 */
public record DiagnosticEvent(Type type, String peer, String detail, Optional<UnitId> unit) {

    /** The kinds of event. */
    public enum Type {
        /** A connection opened. */
        CONNECTED,
        /** A connection closed. */
        DISCONNECTED,
        /** A lost connection opened again. */
        RECONNECTED,
        /** A request got no answer in time. */
        TIMEOUT,
        /** A read was sent again. */
        RETRY,
        /** Received bytes were not a valid unit. */
        MALFORMED_FRAME,
        /** A reply did not match a pending request. */
        UNEXPECTED_REPLY,
        /** A policy refused a request. */
        REQUEST_DENIED,
        /** A connection was refused or closed by a limit or a policy. */
        CONNECTION_REJECTED,
        /** A bound was reached. */
        OVERLOAD,
        /** A peer sent requests faster than permitted. */
        RATE_LIMITED,
        /** A TLS handshake or a certificate check failed. */
        TLS_HANDSHAKE_FAILED,
        /** The data model of the application failed. */
        MODEL_FAILURE,
        /** A fault of the peer was accepted because a tolerance of the builder permits it. */
        FAULT_TOLERATED
    }

    /**
     * Creates an event.
     *
     * @param type   what happened
     * @param peer   the other side, or an empty string
     * @param detail a description
     * @param unit   the unit, or empty
     * @throws NullPointerException if an argument is {@code null}
     */
    public DiagnosticEvent {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(peer, "peer");
        Objects.requireNonNull(detail, "detail");
        Objects.requireNonNull(unit, "unit");
    }

    /**
     * Creates an event that is about no unit.
     *
     * @param type   what happened
     * @param peer   the other side, or an empty string
     * @param detail a description
     * @throws NullPointerException if an argument is {@code null}
     */
    public DiagnosticEvent(Type type, String peer, String detail) {
        this(type, peer, detail, Optional.empty());
    }
}
