package com.monindo.protocol.modbus.tls;

import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.util.List;
import java.util.Objects;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.TrustManagerFactory;

/**
 * TLS settings for Modbus/TCP Security: TLS 1.3 or 1.2, mutual authentication with X.509 certificates, and only
 * cipher suites with forward secrecy and authenticated encryption. There is no fallback to plain Modbus.
 *
 * <p>Each side needs its own certificate chain and private key, and the certificate of the authority that signs the
 * certificates of the peers. The public authorities of the JDK are not used.
 * {@snippet class=JavadocSnippetsTest region=tls-settings}
 *
 * <p>Give the settings to the {@code tls} method of the client or server builder. One {@code ModbusTls} can serve
 * several clients or servers. It is immutable and thread-safe.
 *
 * <p>The library does not change the security or system properties of the JVM.
 *
 * @spec https://www.modbus.org/file/secure/modbussecurityprotocol.pdf
 *       MODBUS/TCP Security Protocol Specification v36
 */
public final class ModbusTls {

    private static final List<String> PROTOCOLS = List.of("TLSv1.3", "TLSv1.2");
    private static final List<String> SUITES = List.of(
            "TLS_AES_128_GCM_SHA256",
            "TLS_AES_256_GCM_SHA384",
            "TLS_ECDHE_ECDSA_WITH_AES_128_GCM_SHA256",
            "TLS_ECDHE_RSA_WITH_AES_128_GCM_SHA256",
            "TLS_ECDHE_ECDSA_WITH_AES_256_GCM_SHA384",
            "TLS_ECDHE_RSA_WITH_AES_256_GCM_SHA384");

    private final SSLContext context;
    private final boolean verifyHostname;

    private ModbusTls(SSLContext context, boolean verifyHostname) {
        this.context = context;
        this.verifyHostname = verifyHostname;
    }

    /**
     * Starts the settings.
     *
     * @return a new builder, with no identity and no trust
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Gives the TLS context, which holds the key and trust material.
     *
     * @return the context
     */
    public SSLContext context() {
        return context;
    }

    /**
     * Gives the parameters of one connection: the protocols, the cipher suites that the JDK supports among the
     * permitted ones, and the checks of the peer. A server requires a client certificate. A client checks the host
     * name of the server unless {@link Builder#verifyHostname(boolean)} turned it off.
     *
     * @param client {@code true} for the client side, {@code false} for the server side
     * @return new parameters
     */
    public SSLParameters parameters(boolean client) {
        SSLParameters parameters = new SSLParameters();
        parameters.setProtocols(PROTOCOLS.toArray(String[]::new));
        List<String> supported = List.of(context.getSupportedSSLParameters().getCipherSuites());
        parameters.setCipherSuites(SUITES.stream().filter(supported::contains).toArray(String[]::new));
        if (!client) {
            parameters.setNeedClientAuth(true);
        } else if (verifyHostname) {
            parameters.setEndpointIdentificationAlgorithm("HTTPS");
        }
        return parameters;
    }

    /** Collects the key and trust material. A builder is not thread-safe. */
    public static final class Builder {

        private KeyStore keys;
        private char[] password;
        private boolean passwordCleared;
        private KeyStore trust;
        private boolean verifyHostname = true;

        private Builder() {
        }

        /**
         * Sets the certificate chain and the private key of this side. Required.
         *
         * @param store    holds one key entry with its whole chain
         * @param password the password of the key; the builder keeps a copy and clears it in {@link #build()}
         * @return this builder
         */
        public Builder identity(KeyStore store, char[] password) {
            this.keys = Objects.requireNonNull(store, "store");
            this.password = password.clone();
            this.passwordCleared = false;
            return this;
        }

        /**
         * Sets the certificate authorities that sign the certificates of the peers. Required: there is no default,
         * and the public authorities of the JDK are not used.
         *
         * @param store the trusted certificates
         * @return this builder
         */
        public Builder trust(KeyStore store) {
            this.trust = Objects.requireNonNull(store, "store");
            return this;
        }

        /**
         * Sets if a client checks that the certificate of the server names the host that it connects to. On by
         * default. A server ignores this setting.
         *
         * @param verify {@code false} only if the certificates cannot name the host
         * @return this builder
         */
        public Builder verifyHostname(boolean verify) {
            this.verifyHostname = verify;
            return this;
        }

        /**
         * Creates the settings, and clears the copy of the password. To build again, call
         * {@link #identity(KeyStore, char[])} again.
         *
         * @return the settings
         * @throws GeneralSecurityException if the key material cannot be used, for example with a wrong password
         * @throws IllegalStateException    if the identity or the trust is not set, or if the password is already
         *                                  cleared by an earlier call
         */
        public ModbusTls build() throws GeneralSecurityException {
            if (keys == null || trust == null) {
                throw new IllegalStateException("identity and trust are both required: authentication is mutual");
            }
            if (passwordCleared) {
                throw new IllegalStateException("the password is cleared: call identity(...) again");
            }
            KeyManagerFactory keyManagers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
            keyManagers.init(keys, password);
            java.util.Arrays.fill(password, '\0');
            passwordCleared = true;
            TrustManagerFactory trustManagers =
                    TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            trustManagers.init(trust);
            SSLContext context = SSLContext.getInstance("TLS");
            context.init(keyManagers.getKeyManagers(), trustManagers.getTrustManagers(), null);
            return new ModbusTls(context, verifyHostname);
        }
    }
}
