package com.monindo.protocol.modbus.codec;

import com.monindo.protocol.modbus.DecodeException;
import com.monindo.protocol.modbus.ExceptionCode;
import java.util.Optional;

/**
 * Gives the exception code that a server answers to a request PDU before it touches any data. A server can still
 * refuse an accepted request, for example for an address that its data model does not have.
 */
public final class RequestValidator {

    private static final int MEI_CANOPEN = 13;

    private RequestValidator() {
    }

    /**
     * Validates a request.
     *
     * @param pdu the request PDU
     * @return the exception code to answer, or empty if the request is well formed and supported
     */
    public static Optional<ExceptionCode> validate(byte[] pdu) {
        try {
            ModbusRequest request = PduCodec.decodeRequest(pdu);
            boolean unsupported = request instanceof ModbusRequest.Raw
                    || request instanceof ModbusRequest.EncapsulatedInterface e && e.meiType() != MEI_CANOPEN;
            return unsupported ? Optional.of(ExceptionCode.ILLEGAL_FUNCTION) : Optional.empty();
        } catch (DecodeException e) {
            return Optional.of(e.exceptionCode().orElse(ExceptionCode.ILLEGAL_DATA_VALUE));
        }
    }
}
