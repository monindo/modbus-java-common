package com.monindo.protocol.modbus.points;

import java.io.IOException;
import java.io.Reader;
import java.util.Arrays;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * An immutable, ordered set of points with unique names, at most {@value #MAX_POINTS}. A name cannot look like an
 * address (for example {@code hr:5} or {@code 40001}) and cannot start with {@code #}, so that each map can be written
 * to a file and read again.
 *
 * <p>Make a map from points that you build, or read one from CSV:
 *
 * {@snippet class=JavadocSnippetsTest region=read-csv-map}
 *
 * <h2 id="csv">CSV format</h2>
 * The first line gives the column names. Each other line gives one point. Empty lines and lines that start with
 * {@code #} are ignored. A field with a comma or a quote is in double quotes, and two quotes stand for one. A field
 * cannot hold a line break.
 *
 * <table class="striped">
 *   <caption>Columns</caption>
 *   <thead>
 *     <tr><th scope="col">Column</th><th scope="col">Content</th><th scope="col">When empty or absent</th></tr>
 *   </thead>
 *   <tbody>
 *     <tr><th scope="row">{@code name}</th><td>the name</td><td>required</td></tr>
 *     <tr><th scope="row">{@code address}</th><td>{@code table:address} (zero-based) or {@code 40001} form</td>
 *         <td>required</td></tr>
 *     <tr><th scope="row">{@code unit}</th><td>0 to 255</td><td>no unit</td></tr>
 *     <tr><th scope="row">{@code type}</th><td>a {@link ValueType#label()}</td>
 *         <td>{@code bool} or {@code uint16}</td></tr>
 *     <tr><th scope="row">{@code bit}</th><td>the bit of a bool in a register, 0 to 15</td>
 *         <td>the whole register</td></tr>
 *     <tr><th scope="row">{@code length}</th><td>registers of a text, 1 to 125</td><td>from the type</td></tr>
 *     <tr><th scope="row">{@code order}</th><td>{@code abcd}, {@code cdab}, {@code badc} or {@code dcba}</td>
 *         <td>{@code abcd}</td></tr>
 *     <tr><th scope="row">{@code scale}</th><td>a number, not 0</td><td>1</td></tr>
 *     <tr><th scope="row">{@code offset}</th><td>a number</td><td>0</td></tr>
 *     <tr><th scope="row">{@code measure}</th><td>unit of measure</td><td>none</td></tr>
 *   </tbody>
 * </table>
 *
 * <p>Two maps are equal if they hold equal points in the same order.
 */
public final class PointMap implements Iterable<Point> {

    /** The most points of one map, 10 000. */
    public static final int MAX_POINTS = 10_000;

    private final Map<String, Point> points;

    private PointMap(Map<String, Point> points) {
        this.points = points;
    }

    /**
     * Makes a map of points.
     *
     * @param points the points, in order
     * @return the map
     * @throws IllegalArgumentException if two points have one name, a name is not valid in a map, or there are more
     *                                  than {@value #MAX_POINTS} points
     */
    public static PointMap of(List<Point> points) {
        if (points.size() > MAX_POINTS) {
            throw new IllegalArgumentException("a map holds at most " + MAX_POINTS + " points");
        }
        Map<String, Point> byName = new LinkedHashMap<>();
        for (Point p : points) {
            requireMapName(p.name());
            if (byName.put(p.name(), p) != null) {
                throw new IllegalArgumentException("two points have the name " + p.name());
            }
        }
        return new PointMap(byName);
    }

    /**
     * Makes a map of points.
     *
     * @param points the points, in order
     * @return the map
     * @throws IllegalArgumentException as for {@link #of(List)}
     */
    public static PointMap of(Point... points) {
        return of(Arrays.asList(points));
    }

    /**
     * Reads a map in the {@linkplain ##csv CSV format}. A line with a problem gives no point, and the result tells why.
     * The method reads at most 4 194 304 characters and lines of 4096 characters. It does not close the reader.
     *
     * @param reader the text
     * @return the valid points and the problems
     * @throws IOException if the reader fails
     */
    public static CsvResult readCsv(Reader reader) throws IOException {
        return PointCsv.read(Objects.requireNonNull(reader, "reader"));
    }

    /**
     * Writes the map in the {@linkplain ##csv CSV format}, with all columns. The method does not close the
     * destination. A spreadsheet program can read a field that starts with {@code =} as a formula: check a map from a
     * source that you do not trust before you open it there.
     *
     * @param out where the text goes
     * @throws IOException if the destination fails
     */
    public void toCsv(Appendable out) throws IOException {
        PointCsv.write(this, out);
    }

    /**
     * Gives the points.
     *
     * @return an unmodifiable list, in order
     */
    public List<Point> points() {
        return List.copyOf(points.values());
    }

    /**
     * Finds a point by name.
     *
     * @param name the name, with the same case
     * @return the point, or empty
     */
    public Optional<Point> find(String name) {
        return Optional.ofNullable(points.get(Objects.requireNonNull(name, "name")));
    }

    /**
     * Gives the number of points.
     *
     * @return 0 to {@value #MAX_POINTS}
     */
    public int size() {
        return points.size();
    }

    @Override
    public Iterator<Point> iterator() {
        return points().iterator();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof PointMap m && points().equals(m.points());
    }

    @Override
    public int hashCode() {
        return points().hashCode();
    }

    @Override
    public String toString() {
        return "PointMap[" + points.size() + " points]";
    }

    static void requireMapName(String name) {
        boolean address;
        try {
            address = AddressForms.parse(name).isPresent();
        } catch (IllegalArgumentException outOfRange) {
            address = true;
        }
        if (address || name.startsWith("#")) {
            throw new IllegalArgumentException(address ? "the name '" + name + "' looks like an address" : "a name cannot start with #: " + name);
        }
    }

    /**
     * What a CSV file gave.
     *
     * @param map      the points of the valid lines
     * @param problems one text for each problem, with its line number; at most 100 and a last line that says so
     */
    public record CsvResult(PointMap map, List<String> problems) {

        /** Copies the list. */
        public CsvResult {
            Objects.requireNonNull(map, "map");
            problems = List.copyOf(problems);
        }

        /**
         * Gives the map if there was no problem.
         *
         * @return the map
         * @throws IllegalArgumentException if there is a problem; the message lists them
         */
        public PointMap requireValid() {
            if (!problems.isEmpty()) {
                throw new IllegalArgumentException(String.join("; ", problems));
            }
            return map;
        }
    }
}
