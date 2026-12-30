package com.monindo.protocol.modbus.serial;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.monindo.protocol.modbus.kb.Requirement;
import com.monindo.protocol.modbus.support.PipeChannel;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(30)
class SerialChannelTest {

    private static final Duration SECOND = Duration.ofSeconds(1);
    private static final Duration SHORT = Duration.ofMillis(20);

    @Test
    @Requirement({"REQ-SER-009", "REQ-RTU-004", "REQ-SER-008"})
    void lineTimesFollowTheSettings() {
        SerialSettings slow = SerialSettings.of(9600, Parity.EVEN);
        assertThat(slow.stopBits()).isOne();
        assertThat(slow.characterTime().toNanos()).isEqualTo(1_145_833);
        assertThat(slow.interCharacterTimeout().toNanos()).isEqualTo(1_718_749);
        assertThat(slow.interFrameDelay().toNanos()).isEqualTo(4_010_415);
        SerialSettings fast = SerialSettings.of(115200, Parity.NONE);
        assertThat(fast.stopBits()).isEqualTo(2);
        assertThat(fast.interCharacterTimeout().toNanos()).isEqualTo(750_000);
        assertThat(fast.interFrameDelay().toNanos()).isEqualTo(1_750_000);
        assertThat(SerialSettings.DEFAULT.parity()).isEqualTo(Parity.EVEN);
        assertThat(SerialMode.values()).startsWith(SerialMode.RTU);
        assertThatIllegalArgumentException().isThrownBy(() -> SerialSettings.of(109, Parity.ODD));
        assertThat(SerialSettings.of(110, Parity.EVEN).interFrameDelay()).isEqualTo(Duration.ofMillis(350));
        assertThatIllegalArgumentException().isThrownBy(() -> SerialSettings.of(4_000_001, Parity.ODD));
        assertThatIllegalArgumentException().isThrownBy(() -> new SerialSettings(9600, 6, Parity.ODD, 1));
        assertThatIllegalArgumentException().isThrownBy(() -> new SerialSettings(9600, 9, Parity.ODD, 1));
        assertThatIllegalArgumentException().isThrownBy(() -> new SerialSettings(9600, 8, Parity.ODD, 0));
        assertThatIllegalArgumentException().isThrownBy(() -> new SerialSettings(9600, 8, Parity.ODD, 3));
    }

    @Test
    void theDefaultsOfAChannelDoNothing() throws IOException {
        SerialChannel channel = new SerialChannel() {
            @Override
            public void open(SerialSettings settings) {
            }

            @Override
            public int read(byte[] buffer, int offset, int length, Duration timeout) {
                return 0;
            }

            @Override
            public void write(byte[] data) {
            }

            @Override
            public void discardInput() {
            }

            @Override
            public void close() {
            }
        };
        channel.drain();
        channel.transmit(true);
        channel.close();
    }

    @Test
    void aSocketCarriesSerialBytes() throws IOException {
        byte[] buffer = new byte[16];
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress());
                SocketSerialChannel channel = SocketSerialChannel.connectTo(
                        new InetSocketAddress("127.0.0.1", server.getLocalPort()), SECOND)) {
            assertThatExceptionOfType(IOException.class).isThrownBy(() -> channel.discardInput());
            channel.open(SerialSettings.DEFAULT);
            try (Socket peer = server.accept()) {
                assertThat(channel.read(buffer, 0, 16, SHORT)).isZero();
                channel.write(new byte[] {1, 2});
                assertThat(peer.getInputStream().readNBytes(2)).containsExactly(1, 2);
                peer.getOutputStream().write(new byte[] {3});
                assertThat(channel.read(buffer, 0, 16, SECOND)).isOne();
                peer.getOutputStream().write(new byte[600]);
                assertThat(channel.read(buffer, 0, 1, SECOND)).isOne();
                channel.discardInput();
                peer.shutdownOutput();
                assertThatExceptionOfType(IOException.class).isThrownBy(() -> {
                    while (channel.read(buffer, 0, 16, SECOND) >= 0) {
                        Thread.onSpinWait();
                    }
                });
            }
        }
    }

    /** A peer that never stops cannot hold the caller: one call drops a limited number of bytes. */
    @Test
    void discardInputOfASocketChannelDropsALimitedNumberOfBytes() throws Exception {
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress());
                SocketSerialChannel channel = SocketSerialChannel.connectTo(
                        new InetSocketAddress("127.0.0.1", server.getLocalPort()), SECOND)) {
            channel.open(SerialSettings.DEFAULT);
            try (Socket peer = server.accept()) {
                AtomicBoolean stop = new AtomicBoolean();
                AtomicLong sent = new AtomicLong();
                Thread talker = new Thread(() -> {
                    byte[] block = new byte[8192];
                    try {
                        while (!stop.get()) {
                            peer.getOutputStream().write(block);
                            sent.addAndGet(block.length);
                        }
                        peer.shutdownOutput();
                    } catch (IOException e) {
                        // The test ended.
                    }
                });
                talker.start();
                byte[] buffer = new byte[8192];
                long read = channel.read(buffer, 0, 1, SECOND);
                channel.discardInput();
                stop.set(true);
                try {
                    while (true) {
                        read += channel.read(buffer, 0, buffer.length, SECOND);
                    }
                } catch (IOException closedByThePeer) {
                    talker.join();
                }
                assertThat(sent.get() - read).isBetween(1L, (long) SocketSerialChannel.DISCARD_MAX);
            }
        }
    }

    @Test
    void aSocketChannelFailsCleanly() throws IOException {
        int port;
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            port = server.getLocalPort();
        }
        SocketSerialChannel refused = SocketSerialChannel.connectTo(new InetSocketAddress("127.0.0.1", port), SECOND);
        assertThatExceptionOfType(IOException.class).isThrownBy(() -> refused.open(SerialSettings.DEFAULT));
        refused.close();
        try (ServerSocket server = new ServerSocket(0, 8, InetAddress.getLoopbackAddress())) {
            SocketSerialChannel closed = SocketSerialChannel.connectTo(
                    new InetSocketAddress("127.0.0.1", server.getLocalPort()), SECOND);
            closed.close();
            assertThatExceptionOfType(IOException.class).isThrownBy(() -> closed.open(SerialSettings.DEFAULT));
            try (Socket socket = new Socket("127.0.0.1", server.getLocalPort());
                    SocketSerialChannel over = SocketSerialChannel.over(socket)) {
                over.open(SerialSettings.DEFAULT);
                over.write(new byte[1]);
            }
        }
    }

    @Test
    void datagramsCarrySerialBytesAndOnlyAcceptedSendersCount() throws IOException {
        byte[] buffer = new byte[16];
        try (UdpSerialChannel slave = UdpSerialChannel.listen(
                new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), InetAddress::isLoopbackAddress)) {
            assertThat(slave.localPort()).isEqualTo(-1);
            assertThatExceptionOfType(IOException.class).isThrownBy(() -> slave.read(buffer, 0, 16, SHORT));
            slave.open(SerialSettings.DEFAULT);
            assertThatExceptionOfType(IOException.class).isThrownBy(() -> slave.write(new byte[1]));
            try (UdpSerialChannel master = UdpSerialChannel.to(
                    new InetSocketAddress("127.0.0.1", slave.localPort()))) {
                master.open(SerialSettings.DEFAULT);
                assertThat(slave.read(buffer, 0, 16, SHORT)).isZero();
                master.write(new byte[] {1, 2, 3});
                assertThat(slave.read(buffer, 0, 2, SECOND)).isEqualTo(2);
                assertThat(slave.read(buffer, 0, 16, SECOND)).isOne();
                slave.write(new byte[] {4});
                assertThat(master.read(buffer, 0, 16, SECOND)).isOne();
                master.write(new byte[] {5, 6});
                assertThat(slave.read(buffer, 0, 1, SECOND)).isOne();
                slave.discardInput();
                assertThat(slave.read(buffer, 0, 1, SHORT)).isZero();
            }
        }
        try (UdpSerialChannel deaf = UdpSerialChannel.listen(
                new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), address -> false)) {
            deaf.open(SerialSettings.DEFAULT);
            try (UdpSerialChannel master = UdpSerialChannel.to(
                    new InetSocketAddress("127.0.0.1", deaf.localPort()))) {
                master.open(SerialSettings.DEFAULT);
                master.write(new byte[] {1});
                assertThat(deaf.read(buffer, 0, 16, Duration.ofMillis(200))).isZero();
            }
        }
        UdpSerialChannel.to(new InetSocketAddress("127.0.0.1", 9)).close();
    }

    /** A late or double reply waits in the socket: the answer of the next request must not be that one. */
    @Test
    void discardInputAlsoDropsTheDatagramsThatNobodyRead() throws Exception {
        byte[] buffer = new byte[16];
        try (UdpSerialChannel slave = UdpSerialChannel.listen(
                new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), InetAddress::isLoopbackAddress)) {
            slave.open(SerialSettings.DEFAULT);
            try (UdpSerialChannel master = UdpSerialChannel.to(
                    new InetSocketAddress("127.0.0.1", slave.localPort()))) {
                master.discardInput();
                master.open(SerialSettings.DEFAULT);
                master.write(new byte[] {1});
                assertThat(slave.read(buffer, 0, 16, SECOND)).isOne();
                for (byte late = 2; late < 5; late++) {
                    slave.write(new byte[] {late});
                }
                Thread.sleep(50);
                master.discardInput();
                slave.write(new byte[] {9});
                assertThat(master.read(buffer, 0, 16, SECOND)).isOne();
                assertThat(buffer[0]).isEqualTo((byte) 9);
                // A peer that never stops cannot hold the caller: one call drops a limited number.
                for (int i = 0; i < UdpSerialChannel.DISCARD_MAX + 1; i++) {
                    slave.write(new byte[] {7});
                }
                Thread.sleep(50);
                master.discardInput();
                assertThat(master.read(buffer, 0, 16, SECOND)).isOne();
                assertThat(master.read(buffer, 0, 16, SHORT)).isZero();
            }
        }
    }

    @Test
    void aGatewayWithoutAnAddressFailsTheOpen() {
        UdpSerialChannel lost = UdpSerialChannel.to(InetSocketAddress.createUnresolved("gateway.invalid", 9));
        assertThatExceptionOfType(IOException.class).isThrownBy(() -> lost.open(SerialSettings.DEFAULT));
        assertThat(lost.localPort()).isEqualTo(-1);
    }

    @Test
    void theMemoryLineOfTheTestsBehavesLikeALine() throws IOException {
        PipeChannel[] line = PipeChannel.pair();
        line[0].failOpen = true;
        assertThatExceptionOfType(IOException.class).isThrownBy(() -> line[0].open(SerialSettings.DEFAULT));
        line[0].failWrite = true;
        assertThatExceptionOfType(IOException.class).isThrownBy(() -> line[0].write(new byte[1]));
        line[1].fail();
        assertThatExceptionOfType(IOException.class).isThrownBy(() -> line[1].read(new byte[1], 0, 1, SECOND));
    }
}
