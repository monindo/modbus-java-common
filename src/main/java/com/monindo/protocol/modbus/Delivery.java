package com.monindo.protocol.modbus;

/**
 * Tells if a request that failed can have reached the device. After a failed write, it tells an operator if the
 * command can have been done.
 *
 * <p>{@link ModbusException#delivery()} gives it. {@link #NOT_SENT} is a promise. When there is any doubt, the value
 * is {@link #UNKNOWN}.
 */
public enum Delivery {
    /** No byte of the request left this library: the device did not get it. It is safe to send the request again. */
    NOT_SENT,
    /**
     * The request was sent, or its send started, and no answer tells what happened. The device can have done it or
     * not. Read the value to know.
     */
    UNKNOWN,
    /**
     * An answer to the request arrived. The failure is about this answer: the device refused the request, or the
     * answer is not correct.
     */
    ANSWERED
}
