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
 * suites with forward secrecy and authenticated encryption. There is no fallback to plain Modbus.
 *
 * <p>The library does not change security or system properties of the JVM.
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
     * @return a builder
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Gives the TLS context.
     *
     * @return the context
     */
    public SSLContext context() {
        return context;
    }

    /**
     * Gives the parameters of one connection.
     *
     * @param client {@code true} for the client side
     * @return new parameters; a server requires a client certificate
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

    /** Collects the key and trust material. */
    public static final class Builder {

        private KeyStore keys;
        private char[] password;
        private KeyStore trust;
        private boolean verifyHostname = true;

        private Builder() {
        }

        /**
         * Sets the own certificate chain and private key.
         *
         * @param store    holds one key entry with its whole chain
         * @param password the password of the key; the builder keeps a copy and clears it in {@link #build()}
         * @return this
         */
        public Builder identity(KeyStore store, char[] password) {
            this.keys = Objects.requireNonNull(store, "store");
            this.password = password.clone();
            return this;
        }

        /**
         * Sets the certificate authorities that sign peer certificates. There is no default: the public authorities
         * of the JDK are not used.
         *
         * @param store the trusted certificates
         * @return this
         */
        public Builder trust(KeyStore store) {
            this.trust = Objects.requireNonNull(store, "store");
            return this;
        }

        /**
         * Sets if a client checks that the server certificate names the host. It is on by default.
         *
         * @param verify {@code false} only if the certificates cannot name the host
         * @return this
         */
        public Builder verifyHostname(boolean verify) {
            this.verifyHostname = verify;
            return this;
        }

        /**
         * Creates the settings.
         *
         * @return the settings
         * @throws GeneralSecurityException if the key material cannot be used
         */
        public ModbusTls build() throws GeneralSecurityException {
            if (keys == null || trust == null) {
                throw new IllegalStateException("identity and trust are both required: authentication is mutual");
            }
            KeyManagerFactory keyManagers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
            keyManagers.init(keys, password);
            java.util.Arrays.fill(password, '\0');
            TrustManagerFactory trustManagers =
                    TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            trustManagers.init(trust);
            SSLContext context = SSLContext.getInstance("TLS");
            context.init(keyManagers.getKeyManagers(), trustManagers.getTrustManagers(), null);
            return new ModbusTls(context, verifyHostname);
        }
    }
}
