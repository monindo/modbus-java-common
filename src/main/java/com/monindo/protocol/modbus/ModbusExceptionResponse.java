package com.monindo.protocol.modbus;

import java.util.Objects;

/**
 * The server answered the request with an exception response: it did not do the request as asked.
 * {@link #exceptionCode()} tells why. {@link #delivery()} is {@link Delivery#ANSWERED}.
 *
 * {@snippet :
 * if (failure instanceof ModbusExceptionResponse refused
 *         && refused.exceptionCode().equals(ExceptionCode.SERVER_DEVICE_BUSY)) {
 *     // send the request again later
 * }
 * }
 */
public final class ModbusExceptionResponse extends ModbusException {

    private static final long serialVersionUID = 1L;

    /** The function code of the request. */
    private final int function;
    /** The exception code of the answer. */
    private final int code;

    /**
     * Creates the failure.
     *
     * @param function the function code of the request
     * @param code     the exception code of the answer
     * @throws NullPointerException if an argument is {@code null}
     */
    public ModbusExceptionResponse(FunctionCode function, ExceptionCode code) {
        super("Exception " + Objects.requireNonNull(code, "code").value() + " (" + code.name() + ") to function "
                + Objects.requireNonNull(function, "function").value(), Delivery.ANSWERED, null);
        this.function = function.value();
        this.code = code.value();
    }

    /**
     * Gives the function code of the request.
     *
     * @return the function code
     */
    public FunctionCode functionCode() {
        return new FunctionCode(function);
    }

    /**
     * Gives the exception code of the answer.
     *
     * @return the exception code
     */
    public ExceptionCode exceptionCode() {
        return new ExceptionCode(code);
    }
}
