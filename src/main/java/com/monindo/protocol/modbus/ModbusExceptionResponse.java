package com.monindo.protocol.modbus;

import java.util.Objects;

/** The server answered a request with an exception response. */
public final class ModbusExceptionResponse extends ModbusException {

    private static final long serialVersionUID = 1L;

    private final int function;
    private final int code;

    /**
     * Creates the failure.
     *
     * @param function the function code of the request
     * @param code     the exception code of the answer
     */
    public ModbusExceptionResponse(FunctionCode function, ExceptionCode code) {
        super("Exception " + Objects.requireNonNull(code, "code").value() + " (" + code.name() + ") to function "
                + Objects.requireNonNull(function, "function").value());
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
