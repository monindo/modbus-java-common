package com.monindo.protocol.modbus;

/**
 * Receives diagnostic events on a thread of the library that does no protocol work. A slow listener loses events. An
 * exception that it throws is ignored.
 */
@FunctionalInterface
public interface DiagnosticListener {

    /**
     * Takes one event.
     *
     * @param event the event
     */
    void onEvent(DiagnosticEvent event);
}
