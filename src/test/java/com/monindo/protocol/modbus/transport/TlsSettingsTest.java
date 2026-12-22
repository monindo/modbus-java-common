package com.monindo.protocol.modbus.transport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.monindo.protocol.modbus.kb.Requirement;
import com.monindo.protocol.modbus.support.TestPki;
import com.monindo.protocol.modbus.tls.ModbusTls;
import java.net.InetAddress;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLPeerUnverifiedException;
import javax.net.ssl.SSLServerSocket;
import javax.net.ssl.SSLSocket;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(60)
@Tag("security")
class TlsSettingsTest {

    @Test
    @Requirement({"SEC-TLS-001", "REQ-SEC-001", "REQ-SEC-002", "REQ-SEC-003", "REQ-SEC-006", "REQ-SEC-008",
        "REQ-SEC-009", "REQ-SEC-012"})
    void onlyModernProtocolsAndSuitesAndAMutualHandshake() throws Exception {
        ModbusTls tls = TestPki.server();
        for (boolean client : new boolean[] {true, false}) {
            SSLParameters parameters = tls.parameters(client);
            assertThat(parameters.getProtocols()).containsExactly("TLSv1.3", "TLSv1.2");
            assertThat(parameters.getCipherSuites())
                    .contains("TLS_ECDHE_RSA_WITH_AES_128_GCM_SHA256", "TLS_ECDHE_ECDSA_WITH_AES_128_GCM_SHA256")
                    .noneMatch(s -> s.contains("NULL") || s.endsWith("_SHA") || s.contains("MD5"));
            assertThat(parameters.getNeedClientAuth()).isEqualTo(!client);
            assertThat(parameters.getEndpointIdentificationAlgorithm()).isEqualTo(client ? "HTTPS" : null);
        }
        assertThat(TestPki.tls("plant", "server", null, "plant").verifyHostname(false).build()
                .parameters(true).getEndpointIdentificationAlgorithm()).isNull();
        assertThat(tls.context()).isNotNull();
    }

    @Test
    void identityAndTrustAreBothRequired() {
        assertThatExceptionOfType(IllegalStateException.class).isThrownBy(() -> ModbusTls.builder().build());
        assertThatExceptionOfType(IllegalStateException.class)
                .isThrownBy(() -> ModbusTls.builder().trust(TestPki.trust("plant")).build());
        assertThatExceptionOfType(IllegalStateException.class).isThrownBy(() -> ModbusTls.builder()
                .identity(TestPki.identity("plant", "server", null), TestPki.PASSWORD.toCharArray()).build());
    }

    @Test
    void aBuilderThatClearedThePasswordNeedsTheIdentityAgain() throws Exception {
        ModbusTls.Builder builder = ModbusTls.builder().trust(TestPki.trust("plant"))
                .identity(TestPki.identity("plant", "server", null), TestPki.PASSWORD.toCharArray());
        builder.build();
        assertThatExceptionOfType(IllegalStateException.class).isThrownBy(builder::build)
                .withMessageContaining("identity(");
        assertThat(builder.identity(TestPki.identity("plant", "server", null), TestPki.PASSWORD.toCharArray())
                .build()).isNotNull();
    }

    @Test
    @Requirement({"REQ-AUTHZ-001", "REQ-AUTHZ-003", "REQ-AUTHZ-004", "REQ-SEC-010"})
    void theRoleComesFromThePeerCertificate() throws Exception {
        assertThat(roleSeen(TestPki.client("operator", "Operator"))).contains("Operator");
        assertThat(roleSeen(TestPki.client("norole", null))).isEmpty();
    }

    private static Optional<String> roleSeen(ModbusTls client) throws Exception {
        ModbusTls server = TestPki.server();
        InetAddress loopback = InetAddress.getByName("127.0.0.1");
        try (SSLServerSocket listener = (SSLServerSocket) server.context().getServerSocketFactory()
                .createServerSocket(0, 1, loopback)) {
            listener.setSSLParameters(server.parameters(false));
            CompletableFuture<Optional<String>> role = new CompletableFuture<>();
            Thread.ofVirtual().start(() -> {
                try (SSLSocket socket = (SSLSocket) listener.accept()) {
                    socket.startHandshake();
                    role.complete(CertificateRole.of(socket.getSession()));
                    socket.getOutputStream().write(1);
                } catch (Exception e) {
                    role.completeExceptionally(e);
                }
            });
            try (SSLSocket socket = (SSLSocket) client.context().getSocketFactory()
                    .createSocket(loopback, listener.getLocalPort())) {
                socket.setSSLParameters(client.parameters(true));
                socket.startHandshake();
                // Each side gets the whole chain up to the authority.
                assertThat(socket.getSession().getPeerCertificates()).hasSize(2);
                socket.getInputStream().read();
            }
            return role.get();
        }
    }

    @Test
    void aSessionWithoutAPeerHasNoRole() throws Exception {
        try (SSLSocket socket = (SSLSocket) TestPki.server().context().getSocketFactory().createSocket()) {
            assertThatExceptionOfType(SSLPeerUnverifiedException.class)
                    .isThrownBy(() -> CertificateRole.of(socket.getSession()));
        }
    }
}
