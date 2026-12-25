package com.monindo.protocol.modbus.points;

import com.monindo.protocol.modbus.UnitId;
import com.monindo.protocol.modbus.WordOrder;
import java.io.IOException;
import java.io.Reader;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The CSV format of a point map (see {@link PointMap}). */
final class PointCsv {

    static final int MAX_CHARS = 4 * 1024 * 1024;
    static final int MAX_LINE = 4096;
    static final int MAX_PROBLEMS = 100;
    private static final int MAX_NUMBER = 70;
    private static final int MAX_NAME = 64;
    private static final List<String> COLUMNS = List.of("name", "unit", "address", "type", "length", "order", "scale",
            "offset", "measure");
    /** Written only when a point uses it, so that the files of maps without it do not change. */
    private static final String BIT = "bit";

    private PointCsv() {
    }

    static PointMap.CsvResult read(Reader reader) throws IOException {
        List<Point> points = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        Map<String, Integer> names = new LinkedHashMap<>();
        Lines lines = new Lines(reader);
        List<String> header = null;
        int number = 0;
        try {
            for (String line = lines.next(); line != null; line = lines.next()) {
                number++;
                if (header == null) {
                    header = header(line, problems);
                    if (header == null) {
                        break;
                    }
                    continue;
                }
                if (line.isBlank() || line.startsWith("#")) {
                    continue;
                }
                try {
                    Point p = point(row(header, line));
                    PointMap.requireMapName(p.name());
                    Integer first = names.putIfAbsent(p.name(), number);
                    if (first != null) {
                        throw new IllegalArgumentException("the name is also on line " + first);
                    }
                    if (points.size() == PointMap.MAX_POINTS) {
                        problem(problems, number, "a map holds at most " + PointMap.MAX_POINTS + " points");
                        break;
                    }
                    points.add(p);
                } catch (IllegalArgumentException e) {
                    problem(problems, number, e.getMessage());
                }
            }
            if (number == 0) {
                problem(problems, 1, "the file is empty");
            }
        } catch (TooLong e) {
            problem(problems, number + 1, e.getMessage());
        }
        return new PointMap.CsvResult(PointMap.of(points), problems);
    }

    private static void problem(List<String> problems, int line, String text) {
        if (problems.size() < MAX_PROBLEMS) {
            problems.add("line " + line + ": " + text);
        } else if (problems.size() == MAX_PROBLEMS) {
            problems.add("more problems are not listed");
        }
    }

    /** The column names, or {@code null} when the file cannot be read. */
    private static List<String> header(String line, List<String> problems) {
        String text = line.startsWith("\uFEFF") ? line.substring(1) : line;
        List<String> header;
        try {
            header = fields(text).stream().map(AddressForms::lower).toList();
        } catch (IllegalArgumentException e) {
            problem(problems, 1, e.getMessage());
            return null;
        }
        if (!header.contains("name") || !header.contains("address")) {
            problem(problems, 1, "the header needs the columns name and address");
            return null;
        }
        List<String> unknown = header.stream().filter(h -> !COLUMNS.contains(h) && !h.equals(BIT)).toList();
        unknown.forEach(h -> problem(problems, 1, "unknown column '" + h + "'"));
        if (!unknown.isEmpty()) {
            return null;
        }
        if (header.size() != header.stream().distinct().count()) {
            problem(problems, 1, "a column is given twice");
            return null;
        }
        return header;
    }

    private static Map<String, String> row(List<String> header, String line) {
        List<String> cells = fields(line);
        if (cells.size() > header.size()) {
            throw new IllegalArgumentException("more cells than columns");
        }
        Map<String, String> row = new LinkedHashMap<>();
        for (int i = 0; i < cells.size(); i++) {
            if (!cells.get(i).isBlank()) {
                row.put(header.get(i), cells.get(i).strip());
            }
        }
        return row;
    }

    private static Point point(Map<String, String> f) {
        String name = f.get("name");
        if (name == null || name.length() > MAX_NAME) {
            throw new IllegalArgumentException("a point needs a name of 1 to " + MAX_NAME + " characters");
        }
        AddressForms.Reference ref = AddressForms.parse(f.getOrDefault("address", "")).orElseThrow(
                () -> new IllegalArgumentException("the address must be table:address or the 5 or 6 digit form"));
        Point.Builder b = switch (ref.table()) {
            case COIL -> Point.coil(name, ref.address());
            case DISCRETE_INPUT -> Point.discreteInput(name, ref.address());
            case INPUT_REGISTER -> Point.inputRegister(name, ref.address());
            case HOLDING_REGISTER -> Point.holdingRegister(name, ref.address());
        };
        if (f.containsKey("unit")) {
            b.unit(new UnitId(whole(f.get("unit"), 0, 255, "unit")));
        }
        if (f.containsKey("type")) {
            b.type(type(f.get("type")));
        }
        if (f.containsKey("length")) {
            b.length(whole(f.get("length"), 1, 125, "length"));
        }
        if (f.containsKey(BIT)) {
            b.bit(whole(f.get(BIT), 0, 15, BIT));
        }
        // A file without an order means ABCD: the format of the command-line tool.
        b.wordOrder(order(f.getOrDefault("order", "abcd")));
        if (f.containsKey("scale")) {
            b.scale(number(f.get("scale"), "scale"));
        }
        if (f.containsKey("offset")) {
            b.offset(number(f.get("offset"), "offset"));
        }
        if (f.containsKey("measure")) {
            b.measure(f.get("measure"));
        }
        return b.build();
    }

    private static ValueType type(String text) {
        for (ValueType t : ValueType.values()) {
            if (t.label().equals(text)) {
                return t;
            }
        }
        throw new IllegalArgumentException("unknown type '" + text + "'");
    }

    private static WordOrder order(String text) {
        for (WordOrder o : WordOrder.values()) {
            if (AddressForms.lower(o.name()).equals(AddressForms.lower(text))) {
                return o;
            }
        }
        throw new IllegalArgumentException("the order is abcd, cdab, badc or dcba");
    }

    private static int whole(String text, int min, int max, String what) {
        try {
            int n = Integer.parseInt(text);
            if (n >= min && n <= max) {
                return n;
            }
        } catch (NumberFormatException e) {
            // reported below
        }
        throw new IllegalArgumentException(what + " must be " + min + " to " + max);
    }

    private static BigDecimal number(String text, String what) {
        try {
            if (text.length() <= MAX_NUMBER) {
                return new BigDecimal(text);
            }
        } catch (NumberFormatException e) {
            // reported below
        }
        throw new IllegalArgumentException(what + " must be a number");
    }

    /** The fields of one line; spaces around an unquoted field are removed. */
    private static List<String> fields(String line) {
        List<String> fields = new ArrayList<>();
        StringBuilder f = new StringBuilder();
        int i = 0;
        while (true) {
            while (i < line.length() && line.charAt(i) == ' ') {
                i++;
            }
            if (i < line.length() && line.charAt(i) == '"') {
                i++;
                while (true) {
                    if (i >= line.length()) {
                        throw new IllegalArgumentException("a quote is not closed");
                    }
                    char c = line.charAt(i++);
                    if (c != '"') {
                        f.append(c);
                    } else if (i < line.length() && line.charAt(i) == '"') {
                        f.append('"');
                        i++;
                    } else {
                        break;
                    }
                }
                while (i < line.length() && line.charAt(i) == ' ') {
                    i++;
                }
                if (i < line.length() && line.charAt(i) != ',') {
                    throw new IllegalArgumentException("text after a closing quote");
                }
                fields.add(f.toString());
            } else {
                int end = line.indexOf(',', i);
                fields.add((end < 0 ? line.substring(i) : line.substring(i, end)).strip());
                i = end < 0 ? line.length() : end;
            }
            f.setLength(0);
            if (i >= line.length()) {
                return fields;
            }
            i++;
        }
    }

    static void write(PointMap map, Appendable out) throws IOException {
        boolean bits = map.points().stream().anyMatch(p -> p.bit().isPresent());
        List<String> header = new ArrayList<>(COLUMNS);
        if (bits) {
            header.add(BIT);
        }
        line(out, header);
        for (Point p : map) {
            List<String> fields = new ArrayList<>(List.of(p.name(), p.unit().map(u -> Integer.toString(u.value())).orElse(""),
                    p.table().label() + ":" + p.address(), p.type().label(), Integer.toString(p.length()),
                    p.wordOrder().name().toLowerCase(Locale.ROOT), p.scale().toPlainString(), p.offset().toPlainString(),
                    p.measure().orElse("")));
            if (bits) {
                fields.add(p.bit().isPresent() ? Integer.toString(p.bit().getAsInt()) : "");
            }
            line(out, fields);
        }
    }

    private static void line(Appendable out, List<String> fields) throws IOException {
        for (int i = 0; i < fields.size(); i++) {
            String v = fields.get(i);
            if (i > 0) {
                out.append(',');
            }
            if (v.indexOf(',') >= 0 || v.indexOf('"') >= 0) {
                out.append('"').append(v.replace("\"", "\"\"")).append('"');
            } else {
                out.append(v);
            }
        }
        out.append("\r\n");
    }

    /** A line or a file over its limit. */
    private static final class TooLong extends IOException {
        private static final long serialVersionUID = 1L;

        TooLong(String message) {
            super(message);
        }
    }

    /** The lines of a reader, with the limits: no line is buffered beyond {@link #MAX_LINE}. */
    private static final class Lines {
        private final Reader reader;
        private final char[] buffer = new char[1024];
        private int position;
        private int end;
        private int total;
        private boolean afterCr;

        Lines(Reader reader) {
            this.reader = reader;
        }

        String next() throws IOException {
            StringBuilder line = new StringBuilder();
            while (true) {
                if (position == end) {
                    end = reader.read(buffer);
                    position = 0;
                    if (end < 0) {
                        end = 0;
                        return line.isEmpty() ? null : line.toString();
                    }
                    total += end;
                    if (total > MAX_CHARS) {
                        throw new TooLong("the file is longer than " + MAX_CHARS + " characters");
                    }
                    continue;
                }
                char c = buffer[position++];
                boolean secondOfPair = afterCr && c == '\n';
                afterCr = c == '\r';
                if (secondOfPair) {
                    continue;
                }
                if (c == '\r' || c == '\n') {
                    return line.toString();
                }
                if (line.length() == MAX_LINE) {
                    throw new TooLong("a line is longer than " + MAX_LINE + " characters");
                }
                line.append(c);
            }
        }
    }
}
