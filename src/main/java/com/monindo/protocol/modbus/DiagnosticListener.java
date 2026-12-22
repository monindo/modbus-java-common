package com.monindo.protocol.modbus;

/**
 * Receives the diagnostic events of a client or a server. Give it to the {@code listener} method of the builder.
 *
 * {@snippet class=JavadocSnippetsTest region=listener}
 *
 * <p>The library calls the listener on one thread of its own, which does no protocol work, so a slow listener delays
 * no request. Events wait in a bounded queue: when the queue is full, the library drops new events and counts them in
 * {@link Statistics#droppedEvents()}. The library ignores an exception that the listener throws.
 * After the client or the server is closed, the listener still gets the events that wait; {@code close()} does not
 * wait for that.
 */
@FunctionalInterface
public interface DiagnosticListener {

    /**
     * Takes one event.
     *
     * @param event the event, never {@code null}
     */
    void onEvent(DiagnosticEvent event);
}
