package com.monindo.protocol.modbus.transport;

import static org.assertj.core.api.Assertions.assertThat;

import com.monindo.protocol.modbus.support.TestPki;
import com.monindo.protocol.modbus.tls.ModbusTls;
import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.SSLServerSocket;
import javax.net.ssl.SSLSocket;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * The library checks no revocation list by itself. These tests keep the way to turn the check on in the Java runtime:
 * system properties that are set when the JVM starts. Each case runs in a new JVM, because the runtime reads one of
 * them only once.
 */
@Timeout(120)
@Tag("security")
class RevocationTest {

    private static final List<String> CHECK = List.of("-Dcom.sun.net.ssl.checkRevocation=true",
            "-Dcom.sun.security.enableCRLDP=true");

    @Test
    void theRuntimeRefusesARevokedServerCertificate() throws Exception {
        assertThat(probe(CHECK, "server")).isEqualTo("client refused, server refused");
    }

    @Test
    void theRuntimeRefusesARevokedClientCertificate() throws Exception {
        assertThat(probe(CHECK, "client")).isEqualTo("client refused, server refused");
    }

    @Test
    void certificatesThatAreNotRevokedPass() throws Exception {
        assertThat(probe(CHECK, "other")).isEqualTo("client accepted, server accepted");
    }

    @Test
    void aListThatCannotBeReadRefusesTheCertificate() throws Exception {
        assertThat(probe(CHECK, "unreachable")).isEqualTo("client refused, server refused");
    }

    @Test
    void withoutThePropertiesARevokedCertificatePasses() throws Exception {
        assertThat(probe(List.of(), "server")).isEqualTo("client accepted, server accepted");
    }

    private static String probe(List<String> options, String revoked) throws Exception {
        List<String> command = new ArrayList<>();
        command.add(Path.of(System.getProperty("java.home"), "bin", "java").toString());
        command.addAll(options);
        command.addAll(List.of("-cp", location(RevocationTest.class) + File.pathSeparator + location(ModbusTls.class),
                RevocationTest.class.getName(), revoked));
        Process process = new ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.INHERIT).start();
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertThat(process.waitFor()).isZero();
        return output.strip();
    }

    /**
     * One handshake with mutual authentication, while a revocation list names one certificate. The argument is the
     * name of that certificate: {@code server}, {@code client} or {@code other}, or {@code unreachable} to publish no
     * list.
     *
     * @param arguments the revoked name
     * @throws Exception if the setup fails
     */
    public static void main(String[] arguments) throws Exception {
        try (ServerSocket lists = new ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"))) {
            String url = "crl=uri:http://127.0.0.1:" + lists.getLocalPort() + "/ca.crl";
            ModbusTls server = settings("server", url);
            ModbusTls client = settings("client", url);
            TestPki.identity("revoking", "other", null, url);
            byte[] list = TestPki.revocationList("revoking", arguments[0]);
            if (arguments[0].equals("unreachable")) {
                lists.close();
            } else {
                Thread.ofPlatform().daemon().start(() -> publish(lists, list));
            }
            System.out.println(handshake(server, client));
        }
    }

    private static String location(Class<?> type) throws URISyntaxException {
        return Path.of(type.getProtectionDomain().getCodeSource().getLocation().toURI()).toString();
    }

    /** Answers each HTTP request with the list, until the socket closes. */
    private static void publish(ServerSocket server, byte[] list) {
        try {
            while (true) {
                try (Socket socket = server.accept()) {
                    BufferedReader request = new BufferedReader(
                            new InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII));
                    for (String line = request.readLine(); line != null && !line.isEmpty(); line = request.readLine()) {
                        continue;
                    }
                    socket.getOutputStream().write(("HTTP/1.1 200 OK\r\nContent-Length: " + list.length
                            + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                    socket.getOutputStream().write(list);
                }
            }
        } catch (IOException closed) {
            // The check is done.
        }
    }

    private static ModbusTls settings(String name, String url) throws GeneralSecurityException {
        return ModbusTls.builder()
                .identity(TestPki.identity("revoking", name, null, url), TestPki.PASSWORD.toCharArray())
                .trust(TestPki.trust("revoking")).build();
    }

    private static String handshake(ModbusTls server, ModbusTls client) throws Exception {
        try (SSLServerSocket listener = (SSLServerSocket) server.context().getServerSocketFactory()
                .createServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
            listener.setSSLParameters(server.parameters(false));
            CompletableFuture<String> accepted = CompletableFuture.supplyAsync(() -> {
                try (SSLSocket socket = (SSLSocket) listener.accept()) {
                    socket.setSoTimeout(20_000);
                    socket.getOutputStream().write(socket.getInputStream().read());
                    return "accepted";
                } catch (IOException e) {
                    return "refused";
                }
            });
            String connected;
            try (SSLSocket socket = (SSLSocket) client.context().getSocketFactory().createSocket()) {
                socket.setSSLParameters(client.parameters(true));
                socket.connect(new InetSocketAddress("127.0.0.1", listener.getLocalPort()), 5_000);
                socket.setSoTimeout(20_000);
                socket.getOutputStream().write(1);
                connected = socket.getInputStream().read() == 1 ? "accepted" : "refused";
            } catch (IOException e) {
                connected = "refused";
            }
            return "client " + connected + ", server " + accepted.get(30, TimeUnit.SECONDS);
        }
    }
}
