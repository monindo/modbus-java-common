package com.monindo.protocol.modbus.transport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.monindo.protocol.modbus.UnitStatistics;
import com.monindo.protocol.modbus.Received;
import com.monindo.protocol.modbus.DataBytes;
import com.monindo.protocol.modbus.DecodeException;
import com.monindo.protocol.modbus.DiagnosticEvent;
import com.monindo.protocol.modbus.UnitId;
import com.monindo.protocol.modbus.codec.AsciiFramer;
import com.monindo.protocol.modbus.codec.Mbap;
import com.monindo.protocol.modbus.codec.RtuDecoder;
import com.monindo.protocol.modbus.codec.RtuFramer;
import com.monindo.protocol.modbus.codec.SerialFrame;
import com.monindo.protocol.modbus.kb.Requirement;
import com.monindo.protocol.modbus.serial.SerialMode;
import com.monindo.protocol.modbus.serial.SerialSettings;
import com.monindo.protocol.modbus.support.PipeChannel;
import java.io.EOFException;
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(30)
class TransportTest {

    private static final UnitId SLAVE = new UnitId(1);
    private static final byte[] PDU = HexFormat.of().parseHex("03006b0003");

    private static byte[] hex(String text) {
        return HexFormat.of().parseHex(text);
    }

    @Test
    void eventsAreCountedAndDelivered() throws InterruptedException {
        List<DiagnosticEvent> seen = new CopyOnWriteArrayList<>();
        CountDownLatch two = new CountDownLatch(2);
        try (Events events = new Events(event -> {
            seen.add(event);
            two.countDown();
            throw new IllegalStateException("a failing listener changes nothing");
        })) {
            events.emit(DiagnosticEvent.Type.TIMEOUT, "p", "a");
            events.emit(DiagnosticEvent.Type.TIMEOUT, "p", "b");
            events.request(SLAVE);
            events.success(SLAVE);
            events.exception(SLAVE, 2);
            events.serial(3, 4);
            assertThat(two.await(10, TimeUnit.SECONDS)).isTrue();
            var statistics = events.statistics();
            assertThat(statistics.requests()).isOne();
            assertThat(statistics.successes()).isOne();
            assertThat(statistics.exceptionsByCode()).containsEntry(2, 1L);
            assertThat(statistics.count(DiagnosticEvent.Type.TIMEOUT)).isEqualTo(2);
            assertThat(statistics.count(DiagnosticEvent.Type.RETRY)).isZero();
            assertThat(statistics.serialChecksumErrors()).isEqualTo(3);
            assertThat(statistics.serialDiscardedBytes()).isEqualTo(4);
            assertThat(seen).extracting(DiagnosticEvent::detail).containsExactly("a", "b");
        }
    }

    @Test
    @Tag("security")
    @Requirement("SEC-OBS-001")
    void aSlowListenerLosesEventsAndBlocksNothing() throws InterruptedException {
        CountDownLatch release = new CountDownLatch(1);
        Events events = new Events(event -> {
            try {
                release.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        for (int i = 0; i < 1000; i++) {
            events.emit(DiagnosticEvent.Type.OVERLOAD, "", "x");
        }
        assertThat(events.statistics().droppedEvents()).isBetween(700L, 744L);
        assertThat(events.statistics().count(DiagnosticEvent.Type.OVERLOAD)).isEqualTo(1000);
        events.close();
        release.countDown();
        Events silent = new Events(null);
        silent.emit(DiagnosticEvent.Type.CONNECTED, "", "no listener");
        silent.close();
        assertThat(silent.statistics().count(DiagnosticEvent.Type.CONNECTED)).isOne();
    }

    @Test
    void closeStillDeliversTheEventsThatWait() throws Exception {
        var seen = new java.util.concurrent.LinkedBlockingQueue<String>();
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Events events = new Events(event -> {
            entered.countDown();
            try {
                release.await();
                seen.add(event.detail());
            } catch (InterruptedException e) {
                seen.add("interrupted");
                Thread.currentThread().interrupt();
            }
        });
        events.emit(DiagnosticEvent.Type.CONNECTED, "", "first");
        assertThat(entered.await(10, TimeUnit.SECONDS)).isTrue();
        events.emit(DiagnosticEvent.Type.DISCONNECTED, "", "last");
        events.close();
        release.countDown();
        assertThat(seen.poll(10, TimeUnit.SECONDS)).isEqualTo("first");
        assertThat(seen.poll(10, TimeUnit.SECONDS)).isEqualTo("last");
    }

    private interface Script {
        void run(Socket peer) throws Exception;
    }

    /** Runs the reader against a peer that writes what the script says. */
    private static List<Mbap.Frame> read(Duration idle, Duration receive, Script script) throws Exception {
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress());
                Socket client = new Socket(server.getInetAddress(), server.getLocalPort());
                Socket peer = server.accept()) {
            peer.setTcpNoDelay(true);
            Thread writer = Thread.ofVirtual().start(() -> {
                try {
                    script.run(peer);
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            });
            try {
                MbapStream stream = new MbapStream(client, idle, receive);
                List<Mbap.Frame> frames = new ArrayList<>();
                for (Mbap.Frame frame = stream.next(); frame != null; frame = stream.next()) {
                    frames.add(frame);
                }
                return frames;
            } finally {
                writer.join();
            }
        }
    }

    @Test
    @Tag("security")
    @Requirement({"SEC-DEC-001", "SEC-DEC-002"})
    void unitsAreReadWhateverTheSegments() throws Exception {
        byte[] unit = Mbap.encode(7, SLAVE, PDU);
        List<Mbap.Frame> frames = read(Duration.ofSeconds(10), Duration.ofSeconds(10), peer -> {
            for (byte b : unit) {
                peer.getOutputStream().write(b);
            }
            byte[] two = new byte[2 * unit.length];
            System.arraycopy(unit, 0, two, 0, unit.length);
            System.arraycopy(unit, 0, two, unit.length, unit.length);
            peer.getOutputStream().write(two);
            peer.shutdownOutput();
        });
        assertThat(frames).hasSize(3).allMatch(f -> f.pdu().equals(DataBytes.of(PDU)));
    }

    @Test
    @Tag("security")
    @Requirement({"SEC-DEC-002", "SEC-DEC-003"})
    void aSlowOrBrokenPeerDoesNotHoldTheReader() {
        Duration second = Duration.ofSeconds(1);
        // Silence between units.
        assertThatExceptionOfType(SocketTimeoutException.class)
                .isThrownBy(() -> read(Duration.ofMillis(100), second, peer -> Thread.sleep(300)));
        // A unit that does not end in time, one byte after another.
        assertThatExceptionOfType(SocketTimeoutException.class).isThrownBy(() -> read(second, Duration.ofMillis(100),
                peer -> {
                    peer.getOutputStream().write(hex("0001"));
                    Thread.sleep(400);
                }));
        assertThatExceptionOfType(EOFException.class).isThrownBy(() -> read(second, second, peer -> {
            peer.getOutputStream().write(hex("000100000006ff03"));
            peer.shutdownOutput();
        }));
        assertThatExceptionOfType(DecodeException.class).isThrownBy(() -> read(second, second,
                peer -> peer.getOutputStream().write(hex("00010000ffffff"))));
    }

    @Test
    void aRefusedHeaderStaysReadableForAnAnomalyReport() throws Exception {
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress());
                Socket client = new Socket(server.getInetAddress(), server.getLocalPort());
                Socket peer = server.accept()) {
            peer.getOutputStream().write(hex("00010000ffffff"));
            MbapStream stream = new MbapStream(client, Duration.ofSeconds(5), Duration.ofSeconds(5));
            assertThatExceptionOfType(DecodeException.class).isThrownBy(stream::next);
            assertThat(stream.header()).isEqualTo(hex("00010000ffffff"));
        }
    }

    private static SerialLink link(PipeChannel channel, SerialMode mode, Events events) {
        return new SerialLink(channel, mode, SerialSettings.DEFAULT, RtuDecoder.Direction.REQUEST,
                Duration.ofMillis(30), Duration.ofMillis(60), events);
    }

    private static List<SerialFrame> pollFor(SerialLink link, Duration time) throws IOException {
        List<SerialFrame> frames = new ArrayList<>();
        for (long end = System.nanoTime() + time.toNanos(); System.nanoTime() < end;) {
            frames.addAll(link.poll(Duration.ofMillis(20)));
        }
        return frames;
    }

    @Test
    @Requirement({"REQ-RTU-002", "REQ-SER-009"})
    void rtuFramesAreSentAfterASilenceAndFound() throws IOException {
        PipeChannel[] line = PipeChannel.pair();
        try (Events events = new Events(null)) {
            SerialLink link = link(line[0], SerialMode.RTU, events);
            link.send(SLAVE, PDU);
            long first = System.nanoTime();
            link.send(SLAVE, PDU);
            assertThat(System.nanoTime() - first).isGreaterThanOrEqualTo(
                    SerialSettings.DEFAULT.interFrameDelay().toNanos());
            assertThat(line[0].directions).containsExactly(true, false, true, false);
            byte[] received = new byte[256];
            int count = line[1].read(received, 0, received.length, Duration.ofSeconds(1));
            assertThat(java.util.Arrays.copyOf(received, count)).isEqualTo(RtuFramer.encode(SLAVE, PDU));

            line[1].write(RtuFramer.encode(SLAVE, PDU));
            assertThat(pollFor(link, Duration.ofMillis(100))).hasSize(1);
        }
    }

    @Test
    @Tag("security")
    @Requirement({"REQ-SER-005", "SEC-SER-001"})
    void theLinkOfASlaveLetsTheResponsesOfOtherSlavesPass() throws IOException {
        PipeChannel[] line = PipeChannel.pair();
        try (Events events = new Events(null)) {
            SerialLink link = new SerialLink(line[0], SerialMode.RTU, SerialSettings.DEFAULT, Set.of(SLAVE),
                    Duration.ofMillis(30), Duration.ofMillis(60), events);
            // The response of slave 9 holds a write to this slave.
            UnitId other = new UnitId(9);
            byte[] hidden = RtuFramer.encode(SLAVE, hex("0600010003"));
            byte[] response = new byte[2 + hidden.length];
            response[0] = 3;
            response[1] = (byte) hidden.length;
            System.arraycopy(hidden, 0, response, 2, hidden.length);
            line[1].write(RtuFramer.encode(other, hex("0300000004")));
            line[1].write(RtuFramer.encode(other, response));
            line[1].write(RtuFramer.encode(SLAVE, PDU));
            assertThat(pollFor(link, Duration.ofMillis(150))).containsExactly(
                    new SerialFrame(other, DataBytes.of(hex("0300000004"))), new SerialFrame(SLAVE, DataBytes.of(PDU)));
            assertThat(link.passedResponses()).isOne();
            assertThat(link.checksumErrors()).isZero();
            assertThat(events.statistics().serialChecksumErrors()).isZero();
        }
        assertThatIllegalArgumentException().isThrownBy(() -> new SerialLink(line[0], SerialMode.RTU,
                SerialSettings.DEFAULT, Set.of(UnitId.BROADCAST), Duration.ofMillis(30), Duration.ofMillis(60), null));
    }

    @Test
    @Tag("security")
    @Requirement({"REQ-RTU-003", "SEC-SER-001"})
    void silenceDiscardsAnIncompleteFrame() throws IOException {
        PipeChannel[] line = PipeChannel.pair();
        try (Events events = new Events(null)) {
            SerialLink link = link(line[0], SerialMode.RTU, events);
            line[1].write(hex("0103006b"));
            assertThat(pollFor(link, Duration.ofMillis(150))).isEmpty();
            assertThat(events.statistics().serialChecksumErrors()).isOne();
            assertThat(events.statistics().serialDiscardedBytes()).isEqualTo(4);
            assertThat(events.statistics().count(DiagnosticEvent.Type.MALFORMED_FRAME)).isOne();
            line[1].write(RtuFramer.encode(SLAVE, PDU));
            assertThat(pollFor(link, Duration.ofMillis(100))).hasSize(1);
            // A frame without a length in its content ends at the silence.
            byte[] echo = RtuFramer.encode(SLAVE, hex("08000001020304"));
            line[1].write(echo);
            assertThat(pollFor(link, Duration.ofMillis(150))).hasSize(1);
        }
    }

    @Test
    @Requirement({"REQ-ASC-003", "REQ-ASC-005"})
    void asciiFramesHaveACharacterTimeAndADelimiter() throws IOException {
        PipeChannel[] line = PipeChannel.pair();
        try (Events events = new Events(null)) {
            SerialLink link = link(line[0], SerialMode.ASCII, events);
            byte[] frame = AsciiFramer.encode(SLAVE, PDU);
            line[1].write(java.util.Arrays.copyOf(frame, 5));
            assertThat(pollFor(link, Duration.ofMillis(200))).isEmpty();
            assertThat(events.statistics().serialChecksumErrors()).isOne();
            line[1].write(frame);
            assertThat(pollFor(link, Duration.ofMillis(50))).hasSize(1);

            link.asciiDelimiter('#');
            line[1].write(AsciiFramer.encode(SLAVE, PDU, '#'));
            assertThat(pollFor(link, Duration.ofMillis(50))).hasSize(1);
            link.send(SLAVE, PDU);
            byte[] received = new byte[64];
            int count = line[1].read(received, 0, received.length, Duration.ofSeconds(1));
            assertThat((char) received[count - 1]).isEqualTo('#');
            line[1].write(frame);
            link.flush();
            assertThat(pollFor(link, Duration.ofMillis(50))).isEmpty();
            assertThatIllegalArgumentException().isThrownBy(() -> link.asciiDelimiter(':'));
            assertThatIllegalArgumentException().isThrownBy(() -> link.asciiDelimiter('A'));
            assertThatIllegalArgumentException().isThrownBy(() -> link.asciiDelimiter('\r'));
            assertThatIllegalArgumentException().isThrownBy(() -> link.asciiDelimiter(300));
        }
    }

    @Test
    void anInterruptedSenderStops() throws IOException {
        PipeChannel[] line = PipeChannel.pair();
        try (Events events = new Events(null)) {
            SerialLink link = new SerialLink(line[0], SerialMode.RTU, SerialSettings.of(300,
                    com.monindo.protocol.modbus.serial.Parity.EVEN), RtuDecoder.Direction.REQUEST,
                    Duration.ofMillis(1), Duration.ofSeconds(1), events);
            link.send(SLAVE, PDU);
            Thread.currentThread().interrupt();
            assertThatExceptionOfType(IOException.class).isThrownBy(() -> link.send(SLAVE, PDU));
            assertThat(Thread.interrupted()).isTrue();
        }
    }

    @Test
    void eachUnitHasItsCounters() {
        UnitId other = new UnitId(255);
        try (Events events = new Events(null)) {
            events.request(SLAVE);
            events.success(SLAVE);
            events.request(other);
            events.exception(other, 2);
            events.emit(DiagnosticEvent.Type.TIMEOUT, other, "p", "a");
            events.emit(DiagnosticEvent.Type.CONNECTED, "p", "about no unit");
            var statistics = events.statistics();
            assertThat(statistics.requests()).isEqualTo(2);
            assertThat(statistics.units()).containsOnlyKeys(SLAVE, other);
            assertThat(statistics.unit(SLAVE).successes()).isOne();
            assertThat(statistics.unit(SLAVE).events()).isEmpty();
            assertThat(statistics.unit(other).exceptionsByCode()).containsEntry(2, 1L);
            assertThat(statistics.unit(other).count(DiagnosticEvent.Type.TIMEOUT)).isOne();
            assertThat(events.statistics(other)).isEqualTo(statistics.unit(other));
            assertThat(events.statistics(new UnitId(9))).isEqualTo(UnitStatistics.NONE);
            assertThat(statistics.unit(new UnitId(9)).count(DiagnosticEvent.Type.TIMEOUT)).isZero();
        }
    }

    private static SerialLink master(PipeChannel channel, SerialMode mode, Duration before, boolean echo,
            Events events) {
        return new SerialLink(channel, mode, SerialSettings.DEFAULT, RtuDecoder.Direction.RESPONSE,
                Duration.ofMillis(30), Duration.ofMillis(60), before, echo, events);
    }

    /** What the line brought tells a wiring fault from a device that is off. */
    @Test
    void theLinkTellsWhatTheLineBrought() throws IOException {
        for (SerialMode mode : SerialMode.values()) {
            PipeChannel[] line = PipeChannel.pair();
            try (Events events = new Events(null)) {
                SerialLink link = master(line[0], mode, Duration.ZERO, false, events);
                link.awaiting(SLAVE);
                link.flush();
                assertThat(pollFor(link, Duration.ofMillis(20))).isEmpty();
                assertThat(link.received()).isEmpty();

                byte[] frame = mode == SerialMode.RTU ? RtuFramer.encode(SLAVE, hex("03020001"))
                        : AsciiFramer.encode(SLAVE, hex("03020001"));
                byte[] damaged = frame.clone();
                // The last character of the check.
                damaged[frame.length - (mode == SerialMode.RTU ? 1 : 3)] ^= 1;
                line[1].write(damaged);
                assertThat(pollFor(link, Duration.ofMillis(120))).isEmpty();
                assertThat(link.received()).containsExactly(Received.WRONG_CHECK);
                assertThat(events.statistics(SLAVE).count(DiagnosticEvent.Type.MALFORMED_FRAME)).isPositive();

                link.flush();
                assertThat(link.received()).isEmpty();
                line[1].write(java.util.Arrays.copyOf(frame, 4));
                assertThat(pollFor(link, Duration.ofMillis(120))).isEmpty();
                assertThat(link.received()).containsExactly(Received.INVALID_BYTES);

                link.flush();
                // 0xFF is no slave address and no ASCII start.
                line[1].write(hex("ffffff"));
                assertThat(pollFor(link, Duration.ofMillis(60))).isEmpty();
                assertThat(link.received()).containsExactly(Received.INVALID_BYTES);

                link.flush();
                line[1].write(frame);
                assertThat(pollFor(link, Duration.ofMillis(60))).hasSize(1);
                assertThat(link.received()).isEmpty();
            }
        }
    }

    @Test
    void theSilenceBeforeAFrameCanBeLonger() throws IOException {
        for (SerialMode mode : SerialMode.values()) {
            PipeChannel[] line = PipeChannel.pair();
            try (Events events = new Events(null)) {
                SerialLink link = master(line[0], mode, Duration.ofMillis(80), false, events);
                link.send(SLAVE, PDU);
                long first = System.nanoTime();
                link.send(new UnitId(2), PDU);
                assertThat(System.nanoTime() - first).isGreaterThanOrEqualTo(Duration.ofMillis(79).toNanos());
            }
        }
    }

    @Test
    @Tag("security")
    void theLocalEchoIsNotAFrame() throws IOException {
        byte[] write = hex("0600010003");
        for (SerialMode mode : SerialMode.values()) {
            byte[] frame = mode == SerialMode.RTU ? RtuFramer.encode(SLAVE, write) : AsciiFramer.encode(SLAVE, write);
            PipeChannel[] line = PipeChannel.pair();
            try (Events events = new Events(null)) {
                SerialLink link = master(line[0], mode, Duration.ZERO, true, events);
                // The echo alone, in two parts.
                link.flush();
                link.send(SLAVE, write);
                line[1].write(java.util.Arrays.copyOf(frame, 3));
                line[1].write(java.util.Arrays.copyOfRange(frame, 3, frame.length));
                assertThat(pollFor(link, Duration.ofMillis(100))).isEmpty();
                assertThat(link.received()).isEmpty();
                // The echo and the confirmation, in one part.
                link.flush();
                link.send(SLAVE, write);
                byte[] both = java.util.Arrays.copyOf(frame, 2 * frame.length);
                System.arraycopy(frame, 0, both, frame.length, frame.length);
                line[1].write(both);
                assertThat(pollFor(link, Duration.ofMillis(100))).hasSize(1);
                // No echo, but the start of the answer looks like one.
                link.flush();
                link.send(SLAVE, hex("0300000001"));
                line[1].write(mode == SerialMode.RTU ? RtuFramer.encode(SLAVE, hex("03020001"))
                        : AsciiFramer.encode(SLAVE, hex("03020001")));
                assertThat(pollFor(link, Duration.ofMillis(100))).hasSize(1);
                // An echo that is cut is noise.
                link.flush();
                link.send(SLAVE, write);
                line[1].write(java.util.Arrays.copyOf(frame, 3));
                assertThat(pollFor(link, Duration.ofMillis(150))).isEmpty();
                assertThat(link.received()).containsExactly(Received.INVALID_BYTES);
            }
        }
    }
}
