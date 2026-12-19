package com.monindo.protocol.modbus.transport;

import com.monindo.protocol.modbus.DecodeException;
import com.monindo.protocol.modbus.DiagnosticEvent;
import com.monindo.protocol.modbus.FunctionCode;
import com.monindo.protocol.modbus.codec.Limits;
import com.monindo.protocol.modbus.codec.Mbap;
import java.lang.module.ModuleDescriptor;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.IntFunction;
import java.util.function.LongSupplier;
import java.util.regex.Pattern;

/**
 * Anomaly reports: with {@code anomalyReports(true)} on the client or the server builder, a frame that the library
 * refuses is logged as one line on the {@link System.Logger} {@value #LOGGER}: a sentence that asks the user to open
 * an issue, then a JSON report ({@value #SCHEMA}) with the redacted frames. The library sends nothing anywhere: the
 * user decides.
 *
 * <p>Bounds: one report per anomaly and device, again at most once an hour with the count of occurrences; at most
 * {@value #MAX_SIGNATURES} anomalies kept; at most {@value #REPORTS_PER_MINUTE} reports a minute. The frames are
 * copied and redacted on the calling thread ({@link FrameRedaction}); a thread of the library writes the line, so a
 * slow log cannot stop protocol work.
 */
public final class AnomalyReports {

    /** The logger of the reports. */
    public static final String LOGGER = "com.monindo.protocol.modbus.anomaly";
    /** The format of a report. */
    public static final String SCHEMA = "modbus-anomaly/1";

    static final String TRACKER = "https://github.com/monindo/";
    static final int MAX_SIGNATURES = 256;
    static final int REPORTS_PER_MINUTE = 10;
    static final long REPEAT_NANOS = TimeUnit.HOURS.toNanos(1);
    private static final long MINUTE_NANOS = TimeUnit.MINUTES.toNanos(1);
    private static final int MAX_DETAIL = 300;
    private static final int MAX_TEXT = 64;
    private static final int MAX_STACK = 16;
    private static final Pattern DIGITS = Pattern.compile("[0-9]+");
    private static final Pattern VERSION = Pattern.compile("[0-9A-Za-z.+-]{1,40}");
    /** The input octets that a decode failure shows in its message: the report holds the whole frame instead. */
    private static final Pattern PEER_BYTES = Pattern.compile(" \\(\\d+ bytes: [0-9a-f.]*\\)");
    private static final Pattern WORD = Pattern.compile("(?<=[a-z])(?=[A-Z])");

    /** Where decoding stopped. */
    public enum Stage {
        /** The MBAP header: length or protocol id. */
        MBAP,
        /** The PDU: function code and data. */
        PDU,
        /** The response decodes, but does not answer its request. */
        EXCHANGE;

        String label() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /**
     * What the client knows of a device: the basic device identification objects that the application read. Texts
     * of the device, kept as they are, at most {@value #MAX_TEXT} characters each; {@code null} when unknown.
     *
     * @param vendorName  object 0x00
     * @param productCode object 0x01
     * @param revision    object 0x02
     */
    public record PeerIdentity(String vendorName, String productCode, String revision) {

        /**
         * Gives the same identity, with the texts of {@code newer} that are known.
         *
         * @param newer the identity read last
         * @return the merged identity
         */
        public PeerIdentity merge(PeerIdentity newer) {
            return new PeerIdentity(newer.vendorName != null ? newer.vendorName : vendorName,
                    newer.productCode != null ? newer.productCode : productCode,
                    newer.revision != null ? newer.revision : revision);
        }

        String vendor() {
            return vendorName + "|" + productCode;
        }
    }

    /**
     * One frame of the exchange, as it was on the wire.
     *
     * @param received whether the library received it; it sent it otherwise
     * @param mbap     whether the octets start with the MBAP header; they are the PDU otherwise
     * @param octets   the octets; the report keeps a redacted copy
     */
    public record Frame(boolean received, boolean mbap, byte[] octets) {

        /** Copies the octets. */
        public Frame {
            octets = octets.clone();
        }

        /**
         * Gives a copy of the octets.
         *
         * @return the copy
         */
        @Override
        public byte[] octets() {
            return octets.clone();
        }
    }

    /**
     * A received Modbus TCP unit, as it was on the wire.
     *
     * @param unit the unit that {@link com.monindo.protocol.modbus.codec.Mbap#decode} gave
     * @return the frame, from the MBAP header to the end of the PDU
     */
    public static Frame received(Mbap.Frame unit) {
        Mbap.Header h = unit.header();
        byte[] pdu = unit.pdu().toByteArray();
        byte[] adu = new byte[Limits.MBAP_HEADER + pdu.length];
        adu[0] = (byte) (h.transactionId() >> 8);
        adu[1] = (byte) h.transactionId();
        adu[2] = (byte) (h.protocolId() >> 8);
        adu[3] = (byte) h.protocolId();
        adu[4] = (byte) (h.length() >> 8);
        adu[5] = (byte) h.length();
        adu[6] = (byte) h.unitId().value();
        System.arraycopy(pdu, 0, adu, Limits.MBAP_HEADER, pdu.length);
        return new Frame(true, true, adu);
    }

    /**
     * What the caller knows of an anomaly, besides its event.
     *
     * @param stage      where decoding stopped
     * @param transport  {@code tcp}, {@code tls}, {@code rtu} or {@code ascii}
     * @param address    the peer as {@link #address} gives it, or {@code null}
     * @param unit       the unit id of the request, or -1
     * @param reason     the reason of the decode failure, or {@code null}
     * @param stack      for an unchecked exception that escaped a decoder, its {@link #libraryFrames}; empty
     *                   otherwise
     * @param frames     the frames, oldest first; the last received one is the frame at fault
     */
    public record Evidence(Stage stage, String transport, String address, int unit, DecodeException.Reason reason,
            List<String> stack, List<Frame> frames) {

        /** Copies the lists. */
        public Evidence {
            stack = List.copyOf(stack);
            frames = List.copyOf(frames);
        }
    }

    private static final class Seen {
        private String id;
        private long loggedAt;
        private long occurrences;
    }

    private final String role;
    private final List<String> tolerances;
    private final Consumer<String> sink;
    private final LongSupplier clock;
    private final Map<String, String> libraries = new ConcurrentHashMap<>();
    private final Map<String, Seen> seen = new LinkedHashMap<>();
    private final SecureRandom random = new SecureRandom();
    private final Object lane = new Object();
    private final ArrayDeque<String> lines = new ArrayDeque<>(REPORTS_PER_MINUTE);
    private volatile IntFunction<PeerIdentity> identities = unit -> null;
    private boolean writing;
    private long windowStart;
    private int inWindow;

    /**
     * Creates the reports of one client or server.
     *
     * @param role       {@code client} or {@code server}
     * @param tolerances the tolerances of the builder, which change what is refused
     * @param sink       receives each line; {@link #systemLogger()} in production
     * @param clock      nanoseconds, as {@link System#nanoTime()}
     */
    public AnomalyReports(String role, Collection<? extends Enum<?>> tolerances, Consumer<String> sink,
            LongSupplier clock) {
        this.role = Objects.requireNonNull(role, "role");
        TreeSet<String> names = new TreeSet<>();
        tolerances.forEach(t -> names.add(t.name()));
        this.tolerances = List.copyOf(names);
        this.sink = Objects.requireNonNull(sink, "sink");
        this.clock = clock;
        this.windowStart = clock.getAsLong();
        libraries.put("modbus-common", version(AnomalyReports.class));
    }

    /**
     * Gives a sink that logs each line at WARNING on {@value #LOGGER}.
     *
     * @return the sink
     */
    public static Consumer<String> systemLogger() {
        System.Logger log = System.getLogger(LOGGER);
        return line -> log.log(System.Logger.Level.WARNING, line);
    }

    /**
     * Adds the version of the library that uses the reports.
     *
     * @param artifact {@code modbus-client} or {@code modbus-server}
     * @param anyClass a class of that library, for its version
     */
    public void library(String artifact, Class<?> anyClass) {
        libraries.put(artifact, version(anyClass));
    }

    /**
     * Sets where the identity of a unit comes from.
     *
     * @param resolver called on the receive thread: it must be quick and never block
     */
    public void identities(IntFunction<PeerIdentity> resolver) {
        this.identities = Objects.requireNonNull(resolver, "resolver");
    }

    /**
     * The peer in a report: a documentation address in place of the real one; the port stays.
     *
     * @param host the host name or address, or {@code null} for a serial line
     * @param port the port, or -1 when unknown
     * @return the address to show, or {@code serial}
     */
    public static String address(String host, int port) {
        if (host == null) {
            return "serial";
        }
        String where = host.indexOf(':') >= 0 ? "[2001:db8::a]" : "192.0.2.10";
        return port < 0 ? where : where + ":" + port;
    }

    /**
     * Reports an anomaly, if the bounds allow it. The frames are copied and redacted before this call returns.
     *
     * @param kind   the event kind
     * @param detail the detail of the event
     * @return {@code detail}, followed by {@code (report <id>)} when a report of this anomaly was logged
     */
    String report(DiagnosticEvent.Type kind, String detail, Evidence evidence) {
        int atFault = atFault(evidence.frames());
        if (atFault < 0) {
            return detail;
        }
        Frame frame = evidence.frames().get(atFault);
        int function = function(frame);
        PeerIdentity identity = evidence.unit() < 0 ? null : identities.apply(evidence.unit());
        String message = message(detail);
        String key = kind + "|" + evidence.stage() + "|" + function + "|" + DIGITS.matcher(message).replaceAll("#")
                + "|" + (identity == null ? "-" : identity.vendor());
        String id;
        long occurrences;
        long now = clock.getAsLong();
        synchronized (seen) {
            Seen s = seen.get(key);
            if (s != null) {
                s.occurrences++;
                if (now - s.loggedAt < REPEAT_NANOS || !budget(now)) {
                    return withId(detail, s.id);
                }
            } else if (seen.size() >= MAX_SIGNATURES || !budget(now)) {
                return detail;
            } else {
                s = new Seen();
                s.occurrences = 1;
                seen.put(key, s);
            }
            s.id = String.format("%08x", random.nextInt());
            s.loggedAt = now;
            id = s.id;
            occurrences = s.occurrences;
        }
        write(line(id, kind, message, evidence, identity, function, atFault, occurrences));
        return withId(detail, id);
    }

    /** The last received frame. */
    private static int atFault(List<Frame> frames) {
        for (int i = frames.size() - 1; i >= 0; i--) {
            if (frames.get(i).received() && frames.get(i).octets().length > 0) {
                return i;
            }
        }
        return -1;
    }

    /** The function code of a frame, without the exception flag, or -1 when the frame holds none. */
    private static int function(Frame frame) {
        int at = frame.mbap() ? FrameRedaction.Layer.MBAP.pduOffset() : 0;
        return frame.octets().length > at ? frame.octets()[at] & 0x7F : -1;
    }

    /** The detail without the input octets of a decode failure, in printable ASCII, within its bound. */
    private static String message(String detail) {
        return cut(sanitize(PEER_BYTES.matcher(detail).replaceAll("")), MAX_DETAIL);
    }

    private static String cut(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max);
    }

    private static String withId(String detail, String id) {
        return detail + " (report " + id + ")";
    }

    /** At most {@value #REPORTS_PER_MINUTE} reports in a minute. Called holding the lock. */
    private boolean budget(long now) {
        if (now - windowStart >= MINUTE_NANOS) {
            windowStart = now;
            inWindow = 0;
        }
        if (inWindow >= REPORTS_PER_MINUTE) {
            return false;
        }
        inWindow++;
        return true;
    }

    /** Hands the line to the writer thread. The budget keeps the queue short; a line that does not fit is lost. */
    private void write(String line) {
        synchronized (lane) {
            if (lines.size() >= REPORTS_PER_MINUTE) {
                return;
            }
            lines.add(line);
            if (writing) {
                return;
            }
            writing = true;
        }
        Thread.ofVirtual().name("modbus-anomaly").start(this::drain);
    }

    private void drain() {
        while (true) {
            String line;
            synchronized (lane) {
                line = lines.poll();
                if (line == null) {
                    writing = false;
                    return;
                }
            }
            try {
                sink.accept(line);
            } catch (RuntimeException e) {
                // A failing log backend loses the line; protocol work goes on.
            }
        }
    }

    // ---- the line ------------------------------------------------------------------------------------------------

    private String line(String id, DiagnosticEvent.Type kind, String message, Evidence e, PeerIdentity identity,
            int function, int atFault, long occurrences) {
        String name = function < 0 ? "-" : functionName(function);
        String reason = e.reason() == null ? "" : e.reason().name();
        String hashed = kind + "|" + e.stage().label() + "|" + name + "|" + reason + "|"
                + DIGITS.matcher(message).replaceAll("#");
        String signature = e.stage().label() + "/" + kind + "/" + name + "/"
                + sha256(hashed.getBytes(StandardCharsets.UTF_8)).substring(0, 4);
        List<String> stack = e.stack();
        String json = json(id, signature, kind, message, e, identity, function, atFault, occurrences, stack);
        String repository = "modbus-java-" + role;
        if (!stack.isEmpty()) {
            return "Modbus anomaly report " + id + " (" + kind + "): possible security issue in the library."
                    + " Do not open a public issue: send this whole line privately, as " + TRACKER + repository
                    + "/security/policy says. " + json;
        }
        return "Modbus anomaly report " + id + " (" + kind + "). Please report it: open " + TRACKER + repository
                + "/issues/new?template=protocol-anomaly.yml&title="
                + URLEncoder.encode("Protocol anomaly " + signature, StandardCharsets.UTF_8)
                + " and paste this whole line (texts, file records and addresses are removed). " + json;
    }

    private String json(String id, String signature, DiagnosticEvent.Type kind, String message, Evidence e,
            PeerIdentity identity, int function, int atFault, long occurrences, List<String> stack) {
        Json j = new Json();
        j.open();
        j.field("schema", SCHEMA);
        j.field("id", id);
        j.field("signature", signature);
        j.field("security", !stack.isEmpty());
        j.field("time", Instant.now().truncatedTo(ChronoUnit.SECONDS).toString());
        j.name("library").open();
        new TreeMap<>(libraries).forEach(j::field);
        j.close();
        j.field("java", Runtime.version().toString());
        String os = System.getProperty("os.name", "unknown");
        j.field("os", cut(os, 40));
        j.field("role", role);
        j.field("transport", e.transport());
        if (!tolerances.isEmpty()) {
            j.name("tolerances").array();
            tolerances.forEach(j::value);
            j.closeArray();
        }
        j.name("event").open();
        j.field("kind", kind.name());
        j.field("stage", e.stage().label());
        j.field("frame", atFault);
        j.field("message", message);
        if (e.reason() != null) {
            j.field("reason", e.reason().name());
        }
        if (function >= 0) {
            j.field("function", function);
        }
        if (e.unit() >= 0) {
            j.field("unit", e.unit());
        }
        if (!stack.isEmpty()) {
            String top = stack.get(0);
            String site = top.substring(top.lastIndexOf('.', top.lastIndexOf('.') - 1) + 1, top.lastIndexOf(':'));
            j.field("site", cut(site, 120));
            j.name("stack").array();
            stack.forEach(j::value);
            j.closeArray();
        }
        j.close();
        if (e.address() != null || identity != null) {
            j.name("peer").open();
            if (e.address() != null) {
                j.field("address", e.address());
            }
            if (identity != null) {
                text(j, "vendorName", identity.vendorName());
                text(j, "productCode", identity.productCode());
                text(j, "revision", identity.revision());
            }
            j.close();
        }
        j.name("frames").array();
        for (Frame f : e.frames()) {
            FrameRedaction.Layer layer = f.mbap() ? FrameRedaction.Layer.MBAP : FrameRedaction.Layer.PDU;
            boolean request = f.received() == role.equals("server");
            FrameRedaction.Redacted r = FrameRedaction.redact(f.octets(), layer, request);
            j.open();
            j.field("dir", f.received() ? "in" : "out");
            j.field("layer", layer.label());
            j.field("hex", HexFormat.of().formatHex(r.octets()));
            j.field("sha256", sha256(r.octets()));
            j.name("redacted").array();
            for (FrameRedaction.Redaction x : r.redactions()) {
                j.open();
                j.field("offset", x.offset());
                j.field("length", x.length());
                j.field("why", x.why());
                j.close();
            }
            j.closeArray();
            j.close();
        }
        j.closeArray();
        j.field("occurrences", occurrences);
        j.close();
        return j.toString();
    }

    /** The name of a function code in a signature: {@code read-holding-registers}, or {@code function-65}. */
    static String functionName(int function) {
        return new FunctionCode(function).definition()
                .map(d -> WORD.matcher(d.name()).replaceAll("-").toLowerCase(Locale.ROOT))
                .orElse("function-" + function);
    }

    /**
     * The library frames of an unchecked exception that escaped a decoder: class, method and line, nothing from its
     * message; at least one line, so that the report asks for private disclosure.
     *
     * @param e the exception that escaped
     * @return the frames, one per line
     */
    public static List<String> libraryFrames(RuntimeException e) {
        List<String> lines = new ArrayList<>();
        for (StackTraceElement f : e.getStackTrace()) {
            String line = f.getClassName() + "." + f.getMethodName() + ":" + f.getLineNumber();
            if (f.getClassName().startsWith("com.monindo.") && lines.size() < MAX_STACK) {
                lines.add(line);
            }
        }
        if (lines.isEmpty()) {
            lines.add("com.monindo.unknown.site:0"); // the report must still ask for private disclosure
        }
        return lines;
    }

    /** A text of the device, at most {@value #MAX_TEXT} characters; the writer keeps printable ASCII only. */
    private static void text(Json j, String name, String value) {
        if (value != null && !value.isEmpty()) {
            j.field(name, cut(value, MAX_TEXT));
        }
    }

    /** Printable ASCII only: any other character becomes '?'. */
    static String sanitize(String text) {
        StringBuilder sb = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            sb.append(c >= 0x20 && c <= 0x7E ? c : '?');
        }
        return sb.toString();
    }

    /** The version of the module of a class, else of its jar, else "unknown". */
    static String version(Class<?> c) {
        return Optional.ofNullable(c.getModule().getDescriptor()).flatMap(ModuleDescriptor::rawVersion)
                .or(() -> Optional.ofNullable(c.getPackage().getImplementationVersion()))
                .filter(v -> VERSION.matcher(v).matches()).orElse("unknown");
    }

    static String sha256(byte[] octets) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(octets));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is missing", e);
        }
    }

    /** A compact JSON writer: the library writes every name, and every string is printable ASCII and escaped. */
    private static final class Json {

        private final StringBuilder sb = new StringBuilder(2048);
        private boolean first = true;

        void open() {
            comma();
            sb.append('{');
            first = true;
        }

        void close() {
            sb.append('}');
            first = false;
        }

        void array() {
            comma();
            sb.append('[');
            first = true;
        }

        void closeArray() {
            sb.append(']');
            first = false;
        }

        Json name(String name) {
            comma();
            string(name);
            sb.append(':');
            first = true; // the value follows without a comma
            return this;
        }

        void field(String name, Object value) {
            name(name);
            value(value);
        }

        void value(Object value) {
            comma();
            if (value instanceof String s) {
                string(s);
            } else {
                sb.append(value); // Boolean, Integer or Long: the library passes nothing else
            }
            first = false;
        }

        private void comma() {
            if (!first) {
                sb.append(',');
            }
            first = false;
        }

        private void string(String s) {
            sb.append('"');
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                if (c == '"' || c == '\\') {
                    sb.append('\\');
                }
                sb.append(c < 0x20 || c > 0x7E ? '?' : c);
            }
            sb.append('"');
        }

        @Override
        public String toString() {
            return sb.toString();
        }
    }
}
