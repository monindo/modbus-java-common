package com.monindo.protocol.modbus;

/**
 * A range of records of a file, to read with Read File Record (function 20). A device can have files 1 to 65535; each
 * file has records 0 to 9999, and each record is one register.
 *
 * {@snippet :
 * FileReference settings = new FileReference(4, 1, 2);   // file 4, records 1 and 2
 * }
 *
 * @param file   1 to 65535
 * @param record 0 to 9999
 * @param length the number of registers, at least 1
 */
public record FileReference(int file, int record, int length) {

    /** The highest record number of a file. */
    public static final int RECORD_MAX = 9999;

    /**
     * Creates a range.
     *
     * @param file   1 to 65535
     * @param record 0 to 9999
     * @param length at least 1; the range ends at record 9999 at the latest
     * @throws IllegalArgumentException if a field is out of range, or if the range ends after record 9999
     */
    public FileReference {
        require(file, record, length);
    }

    static void require(int file, int record, int length) {
        if (file < 1 || file > 0xFFFF) {
            throw new IllegalArgumentException("file out of range 1-65535: " + file);
        }
        if (record < 0 || length < 1 || (long) record + length > RECORD_MAX + 1) {
            throw new IllegalArgumentException("records out of range 0-9999: " + record + " + " + length);
        }
    }
}
