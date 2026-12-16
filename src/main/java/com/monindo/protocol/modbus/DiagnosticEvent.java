package com.monindo.protocol.modbus;

import java.util.Objects;

/**
 * Something that the library observed. The detail never holds keys, passwords or more than a short hexadecimal
 * prefix of peer data.
 *
 * @param type   what happened
 * @param peer   the other side, or an empty string
 * @param detail a description
 */
public record DiagnosticEvent(Type type, String peer, String detail) {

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
     * Validates the content.
     *
     * @param type   what happened
     * @param peer   the other side
     * @param detail a description
     */
    public DiagnosticEvent {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(peer, "peer");
        Objects.requireNonNull(detail, "detail");
    }
}
