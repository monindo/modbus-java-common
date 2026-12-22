package com.monindo.protocol.modbus.points;

import java.util.Optional;

/**
 * The forms of an address in a map file: {@code table:address} with the zero-based address, and the 5 or 6 digit form
 * of device manuals, such as {@code 40001}, with the table digit and a number that starts at 1.
 */
final class AddressForms {

    record Reference(Table table, int address) {
    }

    private AddressForms() {
    }

    /** The reference, or empty when the text is not an address form. */
    static Optional<Reference> parse(String text) {
        int colon = text.indexOf(':');
        if (colon > 0) {
            Table table = table(text.substring(0, colon));
            String number = text.substring(colon + 1);
            if (table == null || !digits(number)) {
                return Optional.empty();
            }
            return reference(table, Integer.parseInt(number), text);
        }
        if ((text.length() == 5 || text.length() == 6) && digits(text)) {
            Table table = switch (text.charAt(0)) {
                case '0' -> Table.COIL;
                case '1' -> Table.DISCRETE_INPUT;
                case '3' -> Table.INPUT_REGISTER;
                case '4' -> Table.HOLDING_REGISTER;
                default -> null;
            };
            if (table != null) {
                return reference(table, Integer.parseInt(text.substring(1)) - 1, text);
            }
        }
        return Optional.empty();
    }

    private static Optional<Reference> reference(Table table, int address, String text) {
        if (address < 0 || address > 0xFFFF) {
            throw new IllegalArgumentException("address out of range: " + text);
        }
        return Optional.of(new Reference(table, address));
    }

    private static Table table(String name) {
        return switch (lower(name)) {
            case "c", "coil", "coils" -> Table.COIL;
            case "di", "discrete", "discrete-input" -> Table.DISCRETE_INPUT;
            case "ir", "input", "input-register" -> Table.INPUT_REGISTER;
            case "hr", "holding", "holding-register" -> Table.HOLDING_REGISTER;
            default -> null;
        };
    }

    /** Lower case for ASCII letters only: no other character becomes a letter of a keyword. */
    static String lower(String text) {
        StringBuilder b = new StringBuilder(text);
        for (int i = 0; i < b.length(); i++) {
            char c = b.charAt(i);
            if (c >= 'A' && c <= 'Z') {
                b.setCharAt(i, (char) (c + ('a' - 'A')));
            }
        }
        return b.toString();
    }

    private static boolean digits(String s) {
        return !s.isEmpty() && s.length() <= 6 && s.chars().allMatch(c -> c >= '0' && c <= '9');
    }
}
