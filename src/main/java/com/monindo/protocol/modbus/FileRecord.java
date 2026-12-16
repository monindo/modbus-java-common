package com.monindo.protocol.modbus;

import java.util.Objects;

/**
 * A range of records of a file with its content.
 *
 * @param file   1 to 65535
 * @param record 0 to 9999
 * @param data   the registers, at least 1
 */
public record FileRecord(int file, int record, RegisterValues data) {

    /**
     * Validates the range.
     *
     * @param file   1 to 65535
     * @param record 0 to 9999
     * @param data   the registers
     */
    public FileRecord {
        Objects.requireNonNull(data, "data");
        FileReference.require(file, record, data.size());
    }
}
