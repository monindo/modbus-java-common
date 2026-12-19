package com.monindo.protocol.modbus;

/**
 * The base class of the failures that the Modbus libraries report. It is unchecked.
 *
 * <p>An asynchronous operation reports a failure through its stage. {@code join()} and {@code get()} wrap the failure
 * in a {@link java.util.concurrent.CompletionException} or an {@link java.util.concurrent.ExecutionException}: take
 * the cause. This method tells the failures apart:
 * {@snippet class=JavadocSnippetsTest region=explain-failure}
 *
 * <p>A message never holds a secret, and holds at most a short hexadecimal prefix of the bytes of the peer.
 */
public abstract class ModbusException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates a failure.
     *
     * @param message the description, without secrets or raw peer data
     */
    protected ModbusException(String message) {
        super(message);
    }
}
