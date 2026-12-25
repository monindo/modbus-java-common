package com.monindo.protocol.modbus.transport;

import com.monindo.protocol.modbus.DecodeException;
import com.monindo.protocol.modbus.DiagnosticEvent;
import com.monindo.protocol.modbus.DiagnosticListener;
import com.monindo.protocol.modbus.Statistics;
import com.monindo.protocol.modbus.UnitId;
import com.monindo.protocol.modbus.UnitStatistics;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLongArray;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.function.Supplier;

/**
 * Counts and delivers diagnostic events. Delivery uses a bounded queue and its own thread, so a listener cannot slow
 * or stop protocol work.
 */
public final class Events implements AutoCloseable {

    private static final int QUEUE = 256;

    private final Counters all = new Counters();
    /** The counters of each unit that had a request or an event: at most one for each unit identifier. */
    private final AtomicReferenceArray<Counters> units = new AtomicReferenceArray<>(256);
    private final LongAdder dropped = new LongAdder();
    private final LongAdder checksumErrors = new LongAdder();
    private final LongAdder discardedBytes = new LongAdder();
    private final BlockingQueue<DiagnosticEvent> queue = new ArrayBlockingQueue<>(QUEUE);
    private final DiagnosticListener listener;
    private final EventLog log = new EventLog();
    private volatile AnomalyReports anomalies;
    private Thread dispatcher;
    private boolean closed;

    /** What is counted for the whole client or server, and again for each unit. */
    private static final class Counters {
        private final LongAdder requests = new LongAdder();
        private final LongAdder successes = new LongAdder();
        private final AtomicLongArray exceptions = new AtomicLongArray(256);
        private final AtomicLongArray counts = new AtomicLongArray(DiagnosticEvent.Type.values().length);

        private Map<Integer, Long> byCode() {
            Map<Integer, Long> byCode = new HashMap<>();
            for (int i = 0; i < exceptions.length(); i++) {
                if (exceptions.get(i) != 0) {
                    byCode.put(i, exceptions.get(i));
                }
            }
            return byCode;
        }

        private Map<DiagnosticEvent.Type, Long> byType() {
            Map<DiagnosticEvent.Type, Long> byType = new EnumMap<>(DiagnosticEvent.Type.class);
            for (DiagnosticEvent.Type type : DiagnosticEvent.Type.values()) {
                if (counts.get(type.ordinal()) != 0) {
                    byType.put(type, counts.get(type.ordinal()));
                }
            }
            return byType;
        }

        private UnitStatistics copy() {
            return new UnitStatistics(requests.sum(), successes.sum(), byCode(), byType());
        }
    }

    /**
     * Creates the counters.
     *
     * @param listener the listener, or {@code null}
     */
    public Events(DiagnosticListener listener) {
        this.listener = listener;
    }

    /**
     * Records an event and logs it. It never waits for the listener.
     *
     * @param type   what happened
     * @param peer   the other side, or an empty string
     * @param detail a description, without secrets or raw peer data
     */
    public void emit(DiagnosticEvent.Type type, String peer, String detail) {
        emit(type, null, peer, detail);
    }

    /**
     * Records an event about a unit and logs it. It never waits for the listener.
     *
     * @param type   what happened
     * @param unit   the unit, or {@code null} for none
     * @param peer   the other side, or an empty string
     * @param detail a description, without secrets or raw peer data
     */
    public void emit(DiagnosticEvent.Type type, UnitId unit, String peer, String detail) {
        record(type, unit, peer, detail, type.name());
    }

    /**
     * Records a refusal that a tolerance of the builder would accept, and names that tolerance.
     *
     * @param type      what happened
     * @param unit      the unit, or {@code null} for none
     * @param peer      the other side, or an empty string
     * @param detail    a description, without secrets or raw peer data
     * @param tolerance the flag that accepts this fault
     */
    public void rejected(DiagnosticEvent.Type type, UnitId unit, String peer, String detail, Enum<?> tolerance) {
        record(type, unit, peer, detail + " " + hint(tolerance), type.name() + flag(tolerance));
    }

    /**
     * Records a fault that was accepted, and names the tolerance that accepted it.
     *
     * @param unit      the unit, or {@code null} for none
     * @param peer      the other side, or an empty string
     * @param detail    a description, without secrets or raw peer data
     * @param tolerance the flag that accepted this fault
     */
    public void tolerated(UnitId unit, String peer, String detail, Enum<?> tolerance) {
        record(DiagnosticEvent.Type.FAULT_TOLERATED, unit, peer, "accepted by " + flag(tolerance) + ": " + detail,
                flag(tolerance));
    }

    /**
     * Turns on anomaly reports, logged on the {@link System.Logger} {@value AnomalyReports#LOGGER}.
     *
     * @param role       {@code client} or {@code server}
     * @param tolerances the tolerances of the builder
     * @param library    a class of the client or the server library, for its version
     */
    public void anomalyReports(String role, Collection<? extends Enum<?>> tolerances, Class<?> library) {
        anomalyReports(new AnomalyReports(role, tolerances, AnomalyReports.systemLogger(), System::nanoTime),
                "modbus-" + role, library);
    }

    /** Turns on anomaly reports that go to a test. */
    void anomalyReports(AnomalyReports reports, String artifact, Class<?> library) {
        reports.library(artifact, library);
        this.anomalies = reports;
    }

    /**
     * Whether anomaly reports are on.
     *
     * @return {@code true} after {@link #anomalyReports(String, Collection, Class)}
     */
    public boolean anomalyReportsOn() {
        return anomalies != null;
    }

    /**
     * Sets where the identity of a unit comes from, when anomaly reports are on.
     *
     * @param resolver called on the receive thread: quick, never blocking
     */
    public void anomalyIdentities(IntFunction<AnomalyReports.PeerIdentity> resolver) {
        AnomalyReports reports = anomalies;
        if (reports != null) {
            reports.identities(resolver);
        }
    }

    /**
     * Records a protocol anomaly of the peer: the event, and a report of its frames when anomaly reports are on.
     *
     * @param type      what happened
     * @param unit      the unit, or {@code null} for none
     * @param peer      the other side, or an empty string
     * @param detail    a description, without secrets or raw peer data
     * @param tolerance the flag that would accept this fault, or {@code null}
     * @param evidence  the frames and what the caller knows; asked only when anomaly reports are on
     * @return the detail of the event, which ends with {@code (report <id>)} when a report was logged for it
     */
    public String anomaly(DiagnosticEvent.Type type, UnitId unit, String peer, String detail, Enum<?> tolerance,
            Supplier<AnomalyReports.Evidence> evidence) {
        AnomalyReports reports = anomalies;
        String shown = reports == null ? detail : reports.report(type, detail, evidence.get());
        if (tolerance == null) {
            emit(type, unit, peer, shown);
        } else {
            rejected(type, unit, peer, shown, tolerance);
        }
        return shown;
    }

    /**
     * Runs a decoder of the library. An unchecked exception that escapes it is a library bug: it is recorded as a
     * {@code MALFORMED_FRAME} event, reported as a possible security issue when anomaly reports are on, and thrown
     * again as the cause of an {@link IllegalStateException}: an unchecked exception still, so the failure behaviour
     * of the caller does not change. A {@link DecodeException} passes unchanged.
     *
     * @param <T>      the type of the decoded value
     * @param decoder  the decoder call
     * @param unit     the unit, or {@code null} for none
     * @param peer     the other side, or an empty string
     * @param evidence the frames, for the exception that escaped
     * @return what the decoder gives
     */
    public <T> T decoding(Supplier<T> decoder, UnitId unit, String peer,
            Function<RuntimeException, AnomalyReports.Evidence> evidence) {
        try {
            return decoder.get();
        } catch (DecodeException e) {
            throw e;
        } catch (RuntimeException e) {
            anomaly(DiagnosticEvent.Type.MALFORMED_FRAME, unit, peer, "decoder failure: " + e.getClass().getName(),
                    null,
                    () -> evidence.apply(e));
            throw new IllegalStateException("decoder failure", e);
        }
    }

    /**
     * Gives what a developer reads in the log and in the exception after a refusal that a tolerance would accept.
     *
     * @param tolerance the flag that accepts the fault
     * @return the hint, which names the builder call to add
     */
    public static String hint(Enum<?> tolerance) {
        return "[refused by strict mode. To accept it, add .tolerate(" + flag(tolerance) + ") to the builder]";
    }

    /**
     * Gives the name of a flag as a developer writes it.
     *
     * @param tolerance the flag
     * @return the enum name with its class, for example {@code ClientTolerance.TRAILING_BYTES}
     */
    public static String flag(Enum<?> tolerance) {
        return tolerance.getDeclaringClass().getSimpleName() + "." + tolerance.name();
    }

    private void record(DiagnosticEvent.Type type, UnitId unit, String peer, String detail, String kind) {
        all.counts.incrementAndGet(type.ordinal());
        if (unit != null) {
            of(unit).counts.incrementAndGet(type.ordinal());
        }
        log.write(type, peer, detail, kind);
        if (listener == null) {
            return;
        }
        if (!queue.offer(new DiagnosticEvent(type, peer, detail, Optional.ofNullable(unit)))) {
            dropped.increment();
            return;
        }
        synchronized (this) {
            if (dispatcher == null && !closed) {
                dispatcher = Thread.ofVirtual().name("modbus-events").start(this::deliver);
            }
        }
    }

    private Counters of(UnitId unit) {
        Counters counters = units.get(unit.value());
        if (counters == null) {
            units.compareAndSet(unit.value(), null, new Counters());
            counters = units.get(unit.value());
        }
        return counters;
    }

    /**
     * Counts one request.
     *
     * @param unit the unit of the request
     */
    public void request(UnitId unit) {
        all.requests.increment();
        of(unit).requests.increment();
    }

    /**
     * Counts one normal answer.
     *
     * @param unit the unit of the request
     */
    public void success(UnitId unit) {
        all.successes.increment();
        of(unit).successes.increment();
    }

    /**
     * Counts one exception answer.
     *
     * @param unit the unit of the request
     * @param code the exception code
     */
    public void exception(UnitId unit, int code) {
        all.exceptions.incrementAndGet(code & 0xFF);
        of(unit).exceptions.incrementAndGet(code & 0xFF);
    }

    /**
     * Adds serial line errors.
     *
     * @param checksum  the number of frames that failed their check
     * @param discarded the number of bytes that belong to no frame
     */
    public void serial(long checksum, long discarded) {
        checksumErrors.add(checksum);
        discardedBytes.add(discarded);
    }

    /**
     * Gives a copy of the counters.
     *
     * @return the counters now
     */
    public Statistics statistics() {
        Map<UnitId, UnitStatistics> byUnit = new HashMap<>();
        for (int i = 0; i < units.length(); i++) {
            Counters counters = units.get(i);
            if (counters != null) {
                byUnit.put(new UnitId(i), counters.copy());
            }
        }
        return new Statistics(all.requests.sum(), all.successes.sum(), all.byCode(), all.byType(), dropped.sum(),
                checksumErrors.sum(), discardedBytes.sum(), byUnit);
    }

    /**
     * Gives a copy of the counters of one unit.
     *
     * @param unit the unit
     * @return the counters now, all 0 if the unit had no request and no event
     */
    public UnitStatistics statistics(UnitId unit) {
        Counters counters = units.get(unit.value());
        return counters == null ? UnitStatistics.NONE : counters.copy();
    }

    private synchronized boolean isClosed() {
        return closed;
    }

    private void deliver() {
        try {
            while (true) {
                // The wait has a limit so that the thread sees close() without an interrupt of the listener.
                DiagnosticEvent event = queue.poll(100, TimeUnit.MILLISECONDS);
                if (event == null) {
                    if (isClosed()) {
                        return;
                    }
                    continue;
                }
                try {
                    listener.onEvent(event);
                } catch (RuntimeException e) {
                    System.getLogger(Events.class.getName())
                            .log(System.Logger.Level.DEBUG, "diagnostic listener failed: " + e.getClass().getName());
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * Ends the delivery. The listener still gets the events that wait, on its thread, and is not interrupted. This
     * method does not wait for it.
     */
    @Override
    public synchronized void close() {
        closed = true;
    }
}
