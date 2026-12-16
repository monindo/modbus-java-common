package com.monindo.protocol.modbus.codec;

import com.monindo.protocol.modbus.Address;
import com.monindo.protocol.modbus.DataBytes;
import com.monindo.protocol.modbus.FileRecord;
import com.monindo.protocol.modbus.FunctionCode;
import com.monindo.protocol.modbus.Quantity;
import java.util.List;
import java.util.Objects;

/** The field checks that the request and response records share. */
final class Checks {

    private Checks() {
    }

    /** The only reference type that the standard defines. */
    static final int FILE_REFERENCE_TYPE = 6;
    /** Bytes of one file reference on the wire: type, file, record and length. */
    static final int FILE_REFERENCE_BYTES = 7;

    static void requireRead(int address, int quantity, int max) {
        Quantity.require(quantity, 1, max);
        Address.requireRange(address, quantity);
    }

    static void requireU16(int value) {
        if (value < 0 || value > 0xFFFF) {
            throw new IllegalArgumentException("value out of range 0-65535: " + value);
        }
    }

    static void requireStatus(int status) {
        if (status != 0 && status != 0xFFFF) {
            throw new IllegalArgumentException("status must be 0 or 65535: " + status);
        }
    }

    static void requireDiagnostics(int subFunction, DataBytes data) {
        requireU16(subFunction);
        boolean sized = subFunction == DiagnosticsSubFunction.RETURN_QUERY_DATA
                ? data.length() <= Limits.PDU_MAX - 3
                : data.length() == 2;
        if (!sized) {
            throw new IllegalArgumentException("diagnostics data length not permitted: " + data.length());
        }
    }

    static void requireWriteGroups(List<FileRecord> groups) {
        long bytes = 0;
        for (FileRecord g : groups) {
            bytes += Checks.FILE_REFERENCE_BYTES + 2L * g.data().size();
        }
        if (bytes < Limits.WRITE_FILE_BYTES_MIN || bytes > Limits.WRITE_FILE_BYTES_MAX) {
            throw new IllegalArgumentException("file record data length out of range 9-251: " + bytes);
        }
    }

    static void requireEncapsulated(int meiType, DataBytes data) {
        Objects.requireNonNull(data, "data");
        if (meiType < 0 || meiType > 0xFF || meiType == PduCodec.MEI_DEVICE_IDENTIFICATION
                || data.length() > Limits.PDU_MAX - 2) {
            throw new IllegalArgumentException("MEI type or data length not permitted: " + meiType);
        }
    }

    static void requireRaw(FunctionCode functionCode, DataBytes data) {
        Objects.requireNonNull(data, "data");
        if (functionCode.definition().isPresent() || data.length() > Limits.PDU_MAX - 1) {
            throw new IllegalArgumentException("not a raw function code or too long: " + functionCode.value());
        }
    }
}
