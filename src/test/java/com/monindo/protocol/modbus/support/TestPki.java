package com.monindo.protocol.modbus.support;

import com.monindo.protocol.modbus.tls.ModbusTls;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Test certificates, made with the keytool of the JDK. They are never stored in the repository. */
public final class TestPki {

    public static final String PASSWORD = "test-only";

    private static final Map<String, Authority> AUTHORITIES = new ConcurrentHashMap<>();

    private record Authority(Path directory, Map<String, KeyStore> identities, KeyStore trust) {
    }

    private TestPki() {
    }

    /**
     * A certificate of the authority that names 127.0.0.1, with a role if one is given. It also names the host of
     * Docker, for the lab containers. An authority whose name starts with {@code rsa} uses RSA keys, any other EC
     * keys. The extensions are {@code keytool -ext} values; they count only for the first certificate of a name.
     */
    public static KeyStore identity(String authority, String name, String role, String... extensions) {
        Authority ca = authority(authority);
        return ca.identities().computeIfAbsent(name,
                n -> issue(ca.directory(), keys(authority), n, role, extensions));
    }

    /** Writes {@code name.pem}, {@code name-key.pem} and {@code ca.pem} for a program that is not Java. */
    public static void pem(Path directory, String authority, String name, String role, String trusted)
            throws IOException, GeneralSecurityException {
        KeyStore identity = identity(authority, name, role);
        Files.writeString(directory.resolve(name + ".pem"),
                block("CERTIFICATE", identity.getCertificate("key").getEncoded()));
        Files.writeString(directory.resolve(name + "-key.pem"),
                block("PRIVATE KEY", identity.getKey("key", PASSWORD.toCharArray()).getEncoded()));
        Files.writeString(directory.resolve("ca.pem"),
                block("CERTIFICATE", trust(trusted).getCertificate("ca").getEncoded()));
    }

    /** A revocation list of the authority, DER encoded, that revokes the named certificate. */
    public static byte[] revocationList(String authority, String name) throws IOException, GeneralSecurityException {
        Path directory = authority(authority).directory();
        X509Certificate revoked = (X509Certificate) identity(authority, name, null).getCertificate("key");
        keytool(directory, "-gencrl", "-alias", "ca", "-keystore", "ca.p12", "-id",
                revoked.getSerialNumber().toString(), "-file", name + ".crl");
        return Files.readAllBytes(directory.resolve(name + ".crl"));
    }

    private static String block(String label, byte[] der) {
        return "-----BEGIN " + label + "-----\n"
                + Base64.getMimeEncoder(64, new byte[] {'\n'}).encodeToString(der)
                + "\n-----END " + label + "-----\n";
    }

    private static List<String> keys(String authority) {
        return authority.startsWith("rsa")
                ? List.of("-keyalg", "RSA", "-keysize", "2048")
                : List.of("-keyalg", "EC", "-groupname", "secp256r1");
    }

    private static String[] join(List<String> first, List<String> keys, String... last) {
        List<String> all = new ArrayList<>(first);
        all.addAll(keys);
        all.addAll(List.of(last));
        return all.toArray(String[]::new);
    }

    public static KeyStore trust(String authority) {
        return authority(authority).trust();
    }

    /** Settings with an identity of authority {@code ca} that trust the authority {@code trusted}. */
    public static ModbusTls.Builder tls(String ca, String name, String role, String trusted) {
        return ModbusTls.builder().identity(identity(ca, name, role), PASSWORD.toCharArray()).trust(trust(trusted));
    }

    public static ModbusTls server() throws GeneralSecurityException {
        return tls("plant", "server", null, "plant").build();
    }

    public static ModbusTls client(String name, String role) throws GeneralSecurityException {
        return tls("plant", name, role, "plant").build();
    }

    private static Authority authority(String name) {
        return AUTHORITIES.computeIfAbsent(name, n -> {
            try {
                Path dir = Files.createTempDirectory("modbus-pki-" + n);
                dir.toFile().deleteOnExit();
                keytool(dir, join(List.of("-genkeypair", "-alias", "ca"), keys(n), "-dname", "CN=" + n, "-ext",
                        "bc:c=ca:true", "-ext", "ku:c=keyCertSign,cRLSign", "-validity", "2", "-keystore", "ca.p12"));
                keytool(dir, "-exportcert", "-alias", "ca", "-keystore", "ca.p12", "-file", "ca.cer");
                KeyStore trust = KeyStore.getInstance("PKCS12");
                trust.load(null, null);
                try (InputStream in = Files.newInputStream(dir.resolve("ca.cer"))) {
                    trust.setCertificateEntry("ca", CertificateFactory.getInstance("X.509").generateCertificate(in));
                }
                return new Authority(dir, new ConcurrentHashMap<>(), trust);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            } catch (GeneralSecurityException e) {
                throw new IllegalStateException(e);
            }
        });
    }

    private static KeyStore issue(Path dir, List<String> algorithm, String name, String role,
            String[] extensions) {
        try {
            String store = name + ".p12";
            keytool(dir, join(List.of("-genkeypair", "-alias", "key"), algorithm, "-dname", "CN=" + name, "-validity",
                    "2", "-keystore", store));
            keytool(dir, "-certreq", "-alias", "key", "-keystore", store, "-file", name + ".csr");
            List<String> sign = new ArrayList<>(List.of("-gencert", "-alias", "ca", "-keystore", "ca.p12", "-infile",
                    name + ".csr", "-outfile", name + ".cer", "-validity", "2", "-ext",
                    "SAN=ip:127.0.0.1,dns:localhost,dns:host.docker.internal"));
            for (String extension : extensions) {
                sign.add("-ext");
                sign.add(extension);
            }
            if (role != null) {
                byte[] text = role.getBytes(StandardCharsets.UTF_8);
                sign.add("-ext");
                sign.add("1.3.6.1.4.1.50316.802.1=0c" + HexFormat.of().toHexDigits((byte) text.length)
                        + HexFormat.of().formatHex(text));
            }
            keytool(dir, sign.toArray(String[]::new));
            keytool(dir, "-importcert", "-alias", "ca", "-keystore", store, "-file", "ca.cer", "-noprompt");
            keytool(dir, "-importcert", "-alias", "key", "-keystore", store, "-file", name + ".cer");
            KeyStore keys = KeyStore.getInstance("PKCS12");
            try (InputStream in = Files.newInputStream(dir.resolve(store))) {
                keys.load(in, PASSWORD.toCharArray());
            }
            return keys;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void keytool(Path directory, String... arguments) throws IOException {
        List<String> command = new ArrayList<>();
        command.add(Path.of(System.getProperty("java.home"), "bin", "keytool").toString());
        command.addAll(List.of(arguments));
        if (command.contains("-keystore")) {
            command.addAll(List.of("-storepass", PASSWORD, "-storetype", "PKCS12"));
        }
        Process process = new ProcessBuilder(command).directory(directory.toFile()).redirectErrorStream(true).start();
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        try {
            if (process.waitFor() != 0) {
                throw new IOException("keytool failed: " + output);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException(e);
        }
    }
}
