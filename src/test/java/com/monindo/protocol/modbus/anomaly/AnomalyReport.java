package com.monindo.protocol.modbus.anomaly;

import com.monindo.protocol.modbus.kb.Json;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * An anomaly report of the library (format {@code modbus-anomaly/1}), or a regression fixture made from one: the
 * report plus {@code issue}, {@code expected} and {@code note}.
 *
 * <p>A report comes from a public issue: it is untrusted input. Validation is strict. Every field has a type, a range
 * and a size. Unknown keys are refused. Each frame must match its SHA-256, and each redaction must lie inside its
 * frame. {@link #parse} throws {@link IllegalArgumentException} with the path of the first bad field.
 * {@code modbus-home/scripts/anomaly.py} applies the same rules: change both together.
 */
public record AnomalyReport(String id, String signature, boolean security, String role, String transport,
        List<String> tolerances, Event event, List<Frame> frames, Optional<String> issue,
        Optional<Expected> expected) {

    public static final String SCHEMA = "modbus-anomaly/1";

    /** Most frames in one report. */
    public static final int MAX_FRAMES = 8;
    /** Most octets in one frame: a Modbus TCP unit. */
    public static final int MAX_FRAME_OCTETS = 260;

    public static final Set<String> STAGES = Set.of("mbap", "pdu", "exchange");
    public static final Set<String> LAYERS = Set.of("mbap", "pdu");
    public static final Set<String> ROLES = Set.of("client", "server");
    public static final Set<String> TRANSPORTS = Set.of("tcp", "tls", "rtu", "ascii");
    public static final Set<String> REDACTIONS = Set.of("text", "file-data", "device-data");
    public static final Set<String> REASONS = Set.of("TRUNCATED", "TRAILING_BYTES", "TOO_LONG", "LENGTH_MISMATCH",
            "ILLEGAL_VALUE", "ILLEGAL_ADDRESS", "UNEXPECTED_FUNCTION", "BAD_CHECKSUM", "BAD_CHARACTER");

    private static final Set<String> REPORT_KEYS = Set.of("schema", "id", "signature", "security", "time", "library",
            "java", "os", "role", "transport", "tolerances", "event", "peer", "frames", "occurrences");
    private static final Set<String> FIXTURE_KEYS = Set.of("issue", "expected", "note");
    private static final Set<String> LIBRARIES = Set.of("modbus-common", "modbus-client", "modbus-server");
    private static final Set<String> EVENT_KEYS = Set.of("kind", "stage", "frame", "message", "reason", "function",
            "unit", "site", "stack");
    /** The identity of the device: the basic device identification objects that the application read. */
    private static final List<String> PEER_TEXTS = List.of("vendorName", "productCode", "revision");
    private static final Set<String> PEER_KEYS = Set.of("address", "vendorName", "productCode", "revision");
    private static final Set<String> FRAME_KEYS = Set.of("dir", "layer", "hex", "sha256", "redacted");
    private static final Set<String> REDACTION_KEYS = Set.of("offset", "length", "why");
    private static final Set<String> EXPECTED_KEYS = Set.of("outcome", "stage", "reason");
    private static final int MAX_REDACTIONS = 128;

    private static final Pattern ID = Pattern.compile("[0-9a-f]{8}");
    private static final Pattern SIGNATURE = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._/-]{0,159}");
    private static final Pattern VERSION = Pattern.compile("[0-9A-Za-z.+-]{1,40}");
    private static final Pattern KIND = Pattern.compile("[A-Z][A-Z_]{0,63}");
    private static final Pattern HEX = Pattern.compile("([0-9a-f]{2})*");
    private static final Pattern SHA256 = Pattern.compile("[0-9a-f]{64}");
    private static final Pattern ISSUE = Pattern.compile("https://[A-Za-z0-9./_-]{1,200}");

    public AnomalyReport {
        tolerances = List.copyOf(tolerances);
        frames = List.copyOf(frames);
    }

    /**
     * What the library saw.
     *
     * @param function the function code of the frame at fault, without the exception flag
     * @param unit     the unit id of the request
     */
    public record Event(String kind, String stage, int frame, String message, Optional<String> reason,
            OptionalInt function, OptionalInt unit, Optional<String> site) {
    }

    /**
     * One frame, as the library logged it: the redacted octets, not those of the wire.
     *
     * @param dir   {@code in} (received) or {@code out} (sent)
     * @param layer where {@link #octets()} start: {@code mbap} (the MBAP header, then the PDU) or {@code pdu}
     */
    public record Frame(String dir, String layer, byte[] octets, List<Redaction> redacted) {

        public Frame {
            octets = octets.clone();
            redacted = List.copyOf(redacted);
        }

        @Override
        public byte[] octets() {
            return octets.clone();
        }

        /** The PDU: the octets after the MBAP header, or all of them. */
        public byte[] pdu() {
            int start = layer.equals("mbap") ? Math.min(7, octets.length) : 0;
            return java.util.Arrays.copyOfRange(octets, start, octets.length);
        }
    }

    /** Octets the library changed before it logged the frame, and why. */
    public record Redaction(int offset, int length, String why) {
    }

    /**
     * The outcome the standard requires, written by the maintainer in a fixture.
     *
     * @param outcome {@code decoded} or {@code refused}
     * @param stage   for {@code refused}, where; for {@code decoded}, optionally the deepest stage reached
     * @param reason  for {@code refused}, optionally the decode failure reason (for example {@code TRUNCATED})
     */
    public record Expected(String outcome, Optional<String> stage, Optional<String> reason) {
    }

    /** Reads a fixture file: a report, optionally with {@code issue}, {@code expected} and {@code note}. */
    public static AnomalyReport read(Path file) throws IOException {
        return parse(Files.readString(file, StandardCharsets.UTF_8), true);
    }

    /**
     * Parses and validates a report.
     *
     * @param fixture whether the fixture keys ({@code issue}, {@code expected}, {@code note}) are allowed
     */
    public static AnomalyReport parse(String json, boolean fixture) {
        Object root;
        try {
            root = Json.parse(json);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("not valid JSON: " + e.getMessage(), e);
        }
        Map<String, Object> o = object(root, "report");
        Set<String> allowed = new HashSet<>(REPORT_KEYS);
        if (fixture) {
            allowed.addAll(FIXTURE_KEYS);
        }
        keys(o, allowed, "report");
        if (!SCHEMA.equals(o.get("schema"))) {
            throw bad("schema", "expected \"" + SCHEMA + "\"");
        }
        String id = text(o, "id", ID, true, "id").orElseThrow();
        String signature = text(o, "signature", SIGNATURE, true, "signature").orElseThrow();
        boolean security = bool(o, "security", "security");
        optionalText(o, "time", 40, "time");
        Map<String, Object> library = object(required(o, "library", "library"), "library");
        keys(library, LIBRARIES, "library");
        if (!library.containsKey("modbus-common")) {
            throw bad("library", "modbus-common is missing");
        }
        for (String k : library.keySet()) {
            text(library, k, VERSION, true, "library." + k);
        }
        optionalText(o, "java", 40, "java").orElseThrow(() -> bad("java", "missing"));
        optionalText(o, "os", 40, "os");
        String role = oneOf(o, "role", ROLES, "role");
        String transport = oneOf(o, "transport", TRANSPORTS, "transport");
        List<String> tolerances = tolerances(o.get("tolerances"));
        List<Frame> frames = frames(o.get("frames"));
        Event event = event(object(required(o, "event", "event"), "event"), frames);
        if (security != event.site().isPresent()) {
            throw bad("event.site", "present exactly when security is true");
        }
        if (o.containsKey("peer")) {
            peer(object(o.get("peer"), "peer"));
        }
        if (o.containsKey("occurrences")) {
            integer(o, "occurrences", 1, Integer.MAX_VALUE, "occurrences");
        }
        Optional<String> issue = text(o, "issue", ISSUE, false, "issue");
        Optional<Expected> expected = o.get("expected") == null ? Optional.empty()
                : Optional.of(expected(object(o.get("expected"), "expected")));
        optionalText(o, "note", 2000, "note");
        return new AnomalyReport(id, signature, security, role, transport, tolerances, event, frames, issue,
                expected);
    }

    /** The frame the event is about. */
    public Frame frameAtFault() {
        return frames.get(event.frame());
    }

    /** The last frame that the library sent before the frame at fault: the request of a client. */
    public Optional<Frame> request() {
        for (int i = event.frame() - 1; i >= 0; i--) {
            if (frames.get(i).dir().equals("out")) {
                return Optional.of(frames.get(i));
            }
        }
        return Optional.empty();
    }

    private static List<String> tolerances(Object value) {
        if (value == null) {
            return List.of();
        }
        List<Object> list = array(value, "tolerances");
        if (list.size() > 16) {
            throw bad("tolerances", "more than 16 names");
        }
        List<String> names = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            if (!(list.get(i) instanceof String s) || !KIND.matcher(s).matches()) {
                throw bad("tolerances[" + i + "]", "a tolerance name");
            }
            names.add(s);
        }
        return names;
    }

    private static Event event(Map<String, Object> e, List<Frame> frames) {
        keys(e, EVENT_KEYS, "event");
        String kind = text(e, "kind", KIND, true, "event.kind").orElseThrow();
        String stage = oneOf(e, "stage", STAGES, "event.stage");
        int frame = integer(e, "frame", 0, frames.size() - 1, "event.frame");
        if (!frames.get(frame).dir().equals("in")) {
            throw bad("event.frame", "the frame at fault is a received frame");
        }
        String message = optionalText(e, "message", 300, "event.message")
                .orElseThrow(() -> bad("event.message", "missing"));
        Optional<String> reason = e.containsKey("reason")
                ? Optional.of(oneOf(e, "reason", REASONS, "event.reason")) : Optional.empty();
        OptionalInt function = e.containsKey("function")
                ? OptionalInt.of(integer(e, "function", 0, 127, "event.function")) : OptionalInt.empty();
        OptionalInt unit = e.containsKey("unit")
                ? OptionalInt.of(integer(e, "unit", 0, 255, "event.unit")) : OptionalInt.empty();
        Optional<String> site = optionalText(e, "site", 120, "event.site");
        if (e.containsKey("stack")) {
            List<Object> stack = array(e.get("stack"), "event.stack");
            if (stack.isEmpty() || stack.size() > 16) {
                throw bad("event.stack", "1 to 16 lines");
            }
            for (int i = 0; i < stack.size(); i++) {
                if (!(stack.get(i) instanceof String s) || s.length() > 200 || !s.startsWith("com.monindo.")) {
                    throw bad("event.stack[" + i + "]", "a library frame of at most 200 characters");
                }
            }
        }
        return new Event(kind, stage, frame, message, reason, function, unit, site);
    }

    private static List<Frame> frames(Object value) {
        List<Object> list = array(value, "frames");
        if (list.isEmpty() || list.size() > MAX_FRAMES) {
            throw bad("frames", "1 to " + MAX_FRAMES + " frames");
        }
        List<Frame> frames = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            String at = "frames[" + i + "]";
            Map<String, Object> f = object(list.get(i), at);
            keys(f, FRAME_KEYS, at);
            String dir = oneOf(f, "dir", Set.of("in", "out"), at + ".dir");
            String layer = oneOf(f, "layer", LAYERS, at + ".layer");
            String hex = text(f, "hex", HEX, true, at + ".hex").orElseThrow();
            byte[] octets = HexFormat.of().parseHex(hex);
            if (octets.length == 0 || octets.length > MAX_FRAME_OCTETS) {
                throw bad(at + ".hex", "1 to " + MAX_FRAME_OCTETS + " octets");
            }
            String sha = text(f, "sha256", SHA256, true, at + ".sha256").orElseThrow();
            if (!sha.equals(sha256(octets))) {
                throw bad(at + ".sha256", "does not match the octets (the hex was changed or cut)");
            }
            List<Redaction> redacted = new ArrayList<>();
            if (f.containsKey("redacted")) {
                List<Object> rs = array(f.get("redacted"), at + ".redacted");
                if (rs.size() > MAX_REDACTIONS) {
                    throw bad(at + ".redacted", "more than " + MAX_REDACTIONS + " redactions");
                }
                for (int j = 0; j < rs.size(); j++) {
                    String rat = at + ".redacted[" + j + "]";
                    Map<String, Object> r = object(rs.get(j), rat);
                    keys(r, REDACTION_KEYS, rat);
                    int offset = integer(r, "offset", 0, octets.length - 1, rat + ".offset");
                    int length = integer(r, "length", 1, octets.length - offset, rat + ".length");
                    redacted.add(new Redaction(offset, length, oneOf(r, "why", REDACTIONS, rat + ".why")));
                }
            }
            frames.add(new Frame(dir, layer, octets, redacted));
        }
        return frames;
    }

    private static void peer(Map<String, Object> p) {
        keys(p, PEER_KEYS, "peer");
        optionalText(p, "address", 64, "peer.address");
        for (String k : PEER_TEXTS) {
            optionalText(p, k, 64, "peer." + k);
        }
    }

    private static Expected expected(Map<String, Object> x) {
        keys(x, EXPECTED_KEYS, "expected");
        String outcome = oneOf(x, "outcome", Set.of("decoded", "refused"), "expected.outcome");
        Optional<String> stage = x.containsKey("stage")
                ? Optional.of(oneOf(x, "stage", STAGES, "expected.stage")) : Optional.empty();
        Optional<String> reason = x.containsKey("reason")
                ? Optional.of(oneOf(x, "reason", REASONS, "expected.reason")) : Optional.empty();
        if (outcome.equals("refused") && stage.isEmpty()) {
            throw bad("expected.stage", "required when the outcome is refused");
        }
        if (outcome.equals("decoded") && reason.isPresent()) {
            throw bad("expected.reason", "only for a refused outcome");
        }
        return new Expected(outcome, stage, reason);
    }

    // ---- field helpers ---------------------------------------------------------------------------------------------

    private static Object required(Map<String, Object> o, String key, String at) {
        Object v = o.get(key);
        if (v == null) {
            throw bad(at, "missing");
        }
        return v;
    }

    private static Map<String, Object> object(Object value, String at) {
        if (!(value instanceof Map<?, ?>)) {
            throw bad(at, "expected an object");
        }
        return Json.object(value);
    }

    private static List<Object> array(Object value, String at) {
        if (!(value instanceof List<?>)) {
            throw bad(at, "expected an array");
        }
        return Json.array(value);
    }

    private static void keys(Map<String, Object> o, Set<String> allowed, String at) {
        for (String k : o.keySet()) {
            if (!allowed.contains(k)) {
                throw bad(at, "unknown key \"" + (k.length() > 40 ? k.substring(0, 40) + "..." : k) + "\"");
            }
        }
    }

    private static Optional<String> text(Map<String, Object> o, String key, Pattern pattern, boolean required,
            String at) {
        Object v = o.get(key);
        if (v == null) {
            if (required) {
                throw bad(at, "missing");
            }
            return Optional.empty();
        }
        if (!(v instanceof String s) || !pattern.matcher(s).matches()) {
            throw bad(at, "does not match " + pattern.pattern());
        }
        return Optional.of(s);
    }

    private static Optional<String> optionalText(Map<String, Object> o, String key, int max, String at) {
        Object v = o.get(key);
        if (v == null) {
            return Optional.empty();
        }
        if (!(v instanceof String s) || s.length() > max || !printable(s)) {
            throw bad(at, "a printable string of at most " + max + " characters");
        }
        return Optional.of(s);
    }

    private static String oneOf(Map<String, Object> o, String key, Set<String> values, String at) {
        Object v = o.get(key);
        if (!(v instanceof String s) || !values.contains(s)) {
            throw bad(at, "expected one of " + new TreeSet<>(values));
        }
        return s;
    }

    private static boolean bool(Map<String, Object> o, String key, String at) {
        if (!(o.get(key) instanceof Boolean b)) {
            throw bad(at, "expected true or false");
        }
        return b;
    }

    private static int integer(Map<String, Object> o, String key, int min, int max, String at) {
        if (!(o.get(key) instanceof Long n) || n < min || n > max) {
            throw bad(at, "expected an integer in " + min + ".." + max);
        }
        return n.intValue();
    }

    /** Printable ASCII only: the library writes nothing else, and the text stays on one log line. */
    private static boolean printable(String s) {
        return s.chars().allMatch(c -> c >= 0x20 && c <= 0x7E);
    }

    static String sha256(byte[] octets) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(octets));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static IllegalArgumentException bad(String at, String why) {
        return new IllegalArgumentException(at + ": " + why);
    }
}
