package com.monindo.protocol.modbus.support;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * A long, seeded fuzz run. Settings are system properties: {@code modbus.fuzz.duration} (ISO-8601, default
 * {@code PT1H}), {@code modbus.fuzz.seed} (default 1) and {@code modbus.fuzz.workers} (default half the processors).
 * The result goes to the console and to {@code target/fuzz/<name>.txt}. A run during which the host slept fails.
 */
public final class Campaign {

    private static final int KEPT_FAILURES = 20;

    private final String name;
    public final Duration duration = Duration.parse(System.getProperty("modbus.fuzz.duration", "PT1H"));
    public final long seed = Long.getLong("modbus.fuzz.seed", 1);
    public final int workers = Integer.getInteger("modbus.fuzz.workers",
            Math.max(1, Runtime.getRuntime().availableProcessors() / 2));
    private final long start = System.nanoTime();
    private final Instant wallStart = Instant.now();
    private final AtomicLong cases = new AtomicLong();
    private final Map<String, AtomicLong> outcomes = new TreeMap<>();
    private final List<String> failures = new ArrayList<>();
    private long failureCount;
    private long nextReport = start + Duration.ofMinutes(1).toNanos();

    public Campaign(String name) {
        this.name = name;
        System.out.println(name + ": duration " + duration + ", seed " + seed + ", workers " + workers);
    }

    /** The work of one worker: it calls {@link #next} until that returns {@code false}. */
    public interface Work {
        void run(int worker, Random random) throws Exception;
    }

    public void run(Work work) throws InterruptedException {
        List<Thread> threads = new ArrayList<>();
        for (int i = 0; i < workers; i++) {
            int worker = i;
            threads.add(Thread.ofPlatform().name(name + "-" + i).start(() -> {
                try {
                    work.run(worker, new Random(seed * 1_000_003 + worker));
                } catch (Throwable e) {
                    fail("worker " + worker + " stopped: " + e, new byte[0]);
                }
            }));
        }
        for (Thread thread : threads) {
            thread.join();
        }
    }

    /** Counts a case, and tells if there is time for it. */
    public boolean next() {
        long now = System.nanoTime();
        if (now - start >= duration.toNanos()) {
            return false;
        }
        cases.incrementAndGet();
        synchronized (this) {
            if (now >= nextReport) {
                nextReport += Duration.ofMinutes(1).toNanos();
                System.out.println(summary());
            }
        }
        return true;
    }

    public synchronized void outcome(String kind) {
        outcomes.computeIfAbsent(kind, k -> new AtomicLong()).incrementAndGet();
    }

    public synchronized void fail(String what, byte[] input) {
        failureCount++;
        if (failures.size() < KEPT_FAILURES) {
            String line = what + " input=" + HexFormat.of().formatHex(input);
            failures.add(line);
            System.out.println("FAILURE " + line);
        }
    }

    /** Writes the report and fails if something went wrong. */
    public synchronized void finish() throws IOException {
        long slept = Duration.between(wallStart, Instant.now()).toNanos() - (System.nanoTime() - start);
        if (slept > Duration.ofSeconds(10).toNanos()) {
            fail("the host slept during the run: it does not count", new byte[0]);
        }
        String report = summary() + "\nstarted " + wallStart + ", seed " + seed + ", workers " + workers + "\n"
                + String.join("\n", failures) + "\n";
        System.out.println(report);
        Path directory = Files.createDirectories(Path.of("target", "fuzz"));
        Files.writeString(directory.resolve(name + ".txt"), report, StandardOpenOption.CREATE,
                StandardOpenOption.TRUNCATE_EXISTING);
        if (failureCount > 0) {
            throw new AssertionError(failureCount + " failures, see target/fuzz/" + name + ".txt");
        }
    }

    private synchronized String summary() {
        return name + ": " + Duration.ofNanos(System.nanoTime() - start).toSeconds() + " s, " + cases.get()
                + " cases, " + failureCount + " failures, " + outcomes;
    }

    /** Changes some bytes, cuts, extends or replaces the input. The result can be empty. */
    public static byte[] mutate(Random random, byte[] input) {
        byte[] data = input.clone();
        for (int round = random.nextInt(4); round >= 0; round--) {
            switch (random.nextInt(6)) {
                case 0 -> {
                    if (data.length > 0) {
                        data[random.nextInt(data.length)] ^= (byte) (1 << random.nextInt(8));
                    }
                }
                case 1 -> {
                    if (data.length > 0) {
                        int[] edges = {0, 1, 2, 0x7D, 0x7E, 0x7F, 0x80, 0xFD, 0xFE, 0xFF};
                        data[random.nextInt(data.length)] = (byte) edges[random.nextInt(edges.length)];
                    }
                }
                case 2 -> data = Arrays.copyOf(data, random.nextInt(data.length + 1));
                case 3 -> {
                    int extra = 1 + random.nextInt(random.nextInt(20) == 0 ? 600 : 8);
                    int old = data.length;
                    data = Arrays.copyOf(data, old + extra);
                    for (int i = old; i < data.length; i++) {
                        data[i] = (byte) random.nextInt(256);
                    }
                }
                case 4 -> {
                    data = new byte[random.nextInt(32)];
                    random.nextBytes(data);
                }
                default -> {
                    if (data.length > 1) {
                        int a = random.nextInt(data.length);
                        int b = random.nextInt(data.length);
                        byte swapped = data[a];
                        data[a] = data[b];
                        data[b] = swapped;
                    }
                }
            }
        }
        return data;
    }
}
