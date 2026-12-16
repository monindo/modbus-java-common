package com.monindo.protocol.modbus.transport;

import com.monindo.protocol.modbus.DiagnosticEvent;
import com.monindo.protocol.modbus.DiagnosticListener;
import com.monindo.protocol.modbus.Statistics;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.atomic.AtomicLongArray;
import java.util.concurrent.atomic.LongAdder;

/**
 * Counts and delivers diagnostic events. Delivery uses a bounded queue and its own thread, so a listener cannot slow
 * or stop protocol work.
 */
public final class Events implements AutoCloseable {

    private static final int QUEUE = 256;

    private final LongAdder requests = new LongAdder();
    private final LongAdder successes = new LongAdder();
    private final LongAdder dropped = new LongAdder();
    private final LongAdder checksumErrors = new LongAdder();
    private final LongAdder discardedBytes = new LongAdder();
    private final AtomicLongArray exceptions = new AtomicLongArray(256);
    private final AtomicLongArray counts = new AtomicLongArray(DiagnosticEvent.Type.values().length);
    private final BlockingQueue<DiagnosticEvent> queue = new ArrayBlockingQueue<>(QUEUE);
    private final DiagnosticListener listener;
    private final EventLog log = new EventLog();
    private Thread dispatcher;
    private boolean closed;

    /**
     * Creates the counters.
     *
     * @param listener the listener, or {@code null}
     */
    public Events(DiagnosticListener listener) {
        this.listener = listener;
    }

    /** Records an event and logs it. It never waits for the listener. */
    public void emit(DiagnosticEvent.Type type, String peer, String detail) {
        record(type, peer, detail, type.name());
    }

    /**
     * Records a refusal that a tolerance of the builder would accept, and names that tolerance.
     *
     * @param tolerance the flag that accepts this fault
     */
    public void rejected(DiagnosticEvent.Type type, String peer, String detail, Enum<?> tolerance) {
        record(type, peer, detail + " " + hint(tolerance), type.name() + flag(tolerance));
    }

    /**
     * Records a fault that was accepted, and names the tolerance that accepted it.
     *
     * @param tolerance the flag that accepted this fault
     */
    public void tolerated(String peer, String detail, Enum<?> tolerance) {
        record(DiagnosticEvent.Type.FAULT_TOLERATED, peer, "accepted by " + flag(tolerance) + ": " + detail,
                flag(tolerance));
    }

    /** What a developer reads in the log and in the exception after a refusal that a tolerance would accept. */
    public static String hint(Enum<?> tolerance) {
        return "[refused by strict mode. To accept it, add .tolerate(" + flag(tolerance) + ") to the builder]";
    }

    /** The name of a flag as a developer writes it. */
    public static String flag(Enum<?> tolerance) {
        return tolerance.getDeclaringClass().getSimpleName() + "." + tolerance.name();
    }

    private void record(DiagnosticEvent.Type type, String peer, String detail, String kind) {
        counts.incrementAndGet(type.ordinal());
        log.write(type, peer, detail, kind);
        if (listener == null) {
            return;
        }
        if (!queue.offer(new DiagnosticEvent(type, peer, detail))) {
            dropped.increment();
            return;
        }
        synchronized (this) {
            if (dispatcher == null && !closed) {
                dispatcher = Thread.ofVirtual().name("modbus-events").start(this::deliver);
            }
        }
    }

    /** Counts one request. */
    public void request() {
        requests.increment();
    }

    /** Counts one normal answer. */
    public void success() {
        successes.increment();
    }

    /** Counts one exception answer. */
    public void exception(int code) {
        exceptions.incrementAndGet(code & 0xFF);
    }

    /** Adds serial line errors. */
    public void serial(long checksum, long discarded) {
        checksumErrors.add(checksum);
        discardedBytes.add(discarded);
    }

    /** Gives a copy of the counters. */
    public Statistics statistics() {
        Map<Integer, Long> byCode = new HashMap<>();
        for (int i = 0; i < exceptions.length(); i++) {
            if (exceptions.get(i) != 0) {
                byCode.put(i, exceptions.get(i));
            }
        }
        Map<DiagnosticEvent.Type, Long> byType = new EnumMap<>(DiagnosticEvent.Type.class);
        for (DiagnosticEvent.Type type : DiagnosticEvent.Type.values()) {
            if (counts.get(type.ordinal()) != 0) {
                byType.put(type, counts.get(type.ordinal()));
            }
        }
        return new Statistics(requests.sum(), successes.sum(), byCode, byType, dropped.sum(), checksumErrors.sum(),
                discardedBytes.sum());
    }

    private void deliver() {
        try {
            while (true) {
                synchronized (this) {
                    if (closed && queue.isEmpty()) {
                        return;
                    }
                }
                DiagnosticEvent event = queue.take();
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

    /** Stops the delivery. Events that wait are lost. */
    @Override
    public synchronized void close() {
        closed = true;
        if (dispatcher != null) {
            dispatcher.interrupt();
        }
    }
}
