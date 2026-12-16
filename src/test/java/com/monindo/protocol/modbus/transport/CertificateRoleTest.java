package com.monindo.protocol.modbus.transport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.monindo.protocol.modbus.DecodeException;
import com.monindo.protocol.modbus.kb.Requirement;
import java.util.HexFormat;
import java.util.List;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.Size;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

class CertificateRoleTest {

    private static byte[] hex(String text) {
        return HexFormat.of().parseHex(text);
    }

    @Test
    @Requirement({"REQ-AUTHZ-001", "REQ-AUTHZ-002"})
    void theRoleIsTheWholeString() {
        assertThat(CertificateRole.parse(hex("040a0c084f70657261746f72"))).isEqualTo("Operator");
        assertThat(CertificateRole.parse(hex("04020c00"))).isEmpty();
        assertThat(CertificateRole.parse(hex("0481830c8180" + "41".repeat(128)))).hasSize(128);
        assertThat(CertificateRole.parse(hex("048201040c820100" + "41".repeat(256)))).hasSize(256);
    }

    @Test
    @Tag("security")
    @Requirement("SEC-TLS-003")
    void onlyStrictDerIsAccepted() {
        for (String bad : List.of("", "04", "0c00", "0400", "04020400", "04030c0041", "04020c01", "040481000c00",
                "04810" + "20c00", "04820002" + "0c00", "0480", "04830000020c00", "04040c02c328", "0481",
                "048200", "04030c800c", "04" + "8204000c8203fc" + "41".repeat(1020))) {
            assertThatExceptionOfType(DecodeException.class).as(bad)
                    .isThrownBy(() -> CertificateRole.parse(hex(bad)));
        }
    }

    @Property(seed = "20261213", tries = 5000)
    @net.jqwik.api.Tag("security")
    @Requirement("SEC-TLS-003")
    boolean randomExtensionsNeverFailInAnotherWay(@ForAll @Size(max = 64) byte[] input) {
        try {
            return CertificateRole.parse(input).length() <= input.length;
        } catch (DecodeException refused) {
            return true;
        }
    }
}
