package com.monindo.protocol.modbus;

import java.util.Objects;

/**
 * A range of records of a file, with its content, to write with Write File Record (function 21). Each register of
 * {@code data} goes to one record.
 *
 * @param file   1 to 65535
 * @param record 0 to 9999
 * @param data   the registers, at least 1
 */
public record FileRecord(int file, int record, RegisterValues data) {

    /**
     * Creates a range with its content.
     *
     * @param file   1 to 65535
     * @param record 0 to 9999
     * @param data   the registers, at least 1; the range ends at record 9999 at the latest
     * @throws IllegalArgumentException if a field is out of range, or if the range ends after record 9999
     */
    public FileRecord {
        Objects.requireNonNull(data, "data");
        FileReference.require(file, record, data.size());
    }
}
