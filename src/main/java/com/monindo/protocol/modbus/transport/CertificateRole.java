package com.monindo.protocol.modbus.transport;

import com.monindo.protocol.modbus.DecodeException;
import com.monindo.protocol.modbus.DecodeException.Reason;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.util.Arrays;
import java.util.Optional;
import javax.net.ssl.SSLPeerUnverifiedException;
import javax.net.ssl.SSLSession;

/**
 * Reads the Modbus role of a certificate: extension 1.3.6.1.4.1.50316.802.1, a DER UTF8String inside the DER OCTET
 * STRING that wraps every extension value. The parser accepts strict DER only.
 */
public final class CertificateRole {

    /** The object identifier of the role extension. */
    public static final String OID = "1.3.6.1.4.1.50316.802.1";

    private static final int OCTET_STRING = 0x04;
    private static final int UTF8_STRING = 0x0C;
    private static final int MAX_BYTES = 1024;

    private CertificateRole() {
    }

    /**
     * Gives the role of the peer of a TLS session.
     *
     * @param session a session with an authenticated peer
     * @return the role, or empty if the certificate has no role extension
     * @throws SSLPeerUnverifiedException if the peer is not authenticated
     * @throws DecodeException            if the extension is not a valid role
     */
    public static Optional<String> of(SSLSession session) throws SSLPeerUnverifiedException {
        Certificate[] chain = session.getPeerCertificates();
        if (chain.length == 0 || !(chain[0] instanceof X509Certificate certificate)) {
            throw new SSLPeerUnverifiedException("the peer has no X.509 certificate");
        }
        byte[] value = certificate.getExtensionValue(OID);
        return value == null ? Optional.empty() : Optional.of(parse(value));
    }

    /**
     * Parses the value of the extension, as {@link X509Certificate#getExtensionValue} gives it.
     *
     * @param extension the wrapped value
     * @return the role
     * @throws DecodeException if it is not strict DER with one UTF-8 string
     */
    public static String parse(byte[] extension) {
        if (extension.length > MAX_BYTES) {
            throw DecodeException.of(Reason.TOO_LONG, "role extension longer than 1024 bytes", extension);
        }
        byte[] inner = content(extension, OCTET_STRING);
        byte[] text = content(inner, UTF8_STRING);
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(text)).toString();
        } catch (CharacterCodingException e) {
            throw DecodeException.of(Reason.BAD_CHARACTER, "role is not UTF-8", extension);
        }
    }

    /** The content of one DER element with the given tag, which must fill the whole input. */
    private static byte[] content(byte[] element, int tag) {
        if (element.length < 2 || (element[0] & 0xFF) != tag) {
            throw DecodeException.of(Reason.ILLEGAL_VALUE, "unexpected DER tag or length", element);
        }
        int length = element[1] & 0xFF;
        int start = 2;
        if (length == 0x81 && element.length >= 3) {
            length = element[2] & 0xFF;
            start = 3;
            require(length >= 0x80, element);
        } else if (length == 0x82 && element.length >= 4) {
            length = (element[2] & 0xFF) << 8 | element[3] & 0xFF;
            start = 4;
            require(length >= 0x100, element);
        } else {
            require(length < 0x80, element);
        }
        require(length == element.length - start, element);
        return Arrays.copyOfRange(element, start, element.length);
    }

    private static void require(boolean valid, byte[] element) {
        if (!valid) {
            throw DecodeException.of(Reason.LENGTH_MISMATCH, "DER length not permitted", element);
        }
    }
}
