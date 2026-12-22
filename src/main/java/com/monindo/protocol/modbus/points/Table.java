package com.monindo.protocol.modbus.points;

/** One of the four tables of a Modbus device, with the most items of one request. */
public enum Table {
    /** Bits that a client reads and writes. */
    COIL("coil", true, true),
    /** Bits that a client reads. */
    DISCRETE_INPUT("di", true, false),
    /** Registers that a client reads. */
    INPUT_REGISTER("ir", false, false),
    /** Registers that a client reads and writes. */
    HOLDING_REGISTER("hr", false, true);

    private final String label;
    private final boolean bits;
    private final boolean writable;

    Table(String label, boolean bits, boolean writable) {
        this.label = label;
        this.bits = bits;
        this.writable = writable;
    }

    /**
     * Gives the short name, as a map file writes it.
     *
     * @return {@code coil}, {@code di}, {@code ir} or {@code hr}
     */
    public String label() {
        return label;
    }

    /**
     * Tells if the items are bits.
     *
     * @return {@code true} for coils and discrete inputs
     */
    public boolean bits() {
        return bits;
    }

    /**
     * Tells if a client can write the table.
     *
     * @return {@code true} for coils and holding registers
     */
    public boolean writable() {
        return writable;
    }

    /**
     * Gives the most items of one read request.
     *
     * @return 2000 bits or 125 registers
     */
    public int maxRead() {
        return bits ? 2000 : 125;
    }

    /**
     * Gives the most items of one write request.
     *
     * @return 1968 bits or 123 registers; 0 for a table that a client cannot write
     */
    public int maxWrite() {
        if (!writable) {
            return 0;
        }
        return bits ? 1968 : 123;
    }
}
