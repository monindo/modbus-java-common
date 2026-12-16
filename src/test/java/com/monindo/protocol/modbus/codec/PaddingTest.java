package com.monindo.protocol.modbus.codec;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HexFormat;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PaddingTest {

    private static final HexFormat HEX = HexFormat.of();

    @ParameterizedTest
    @ValueSource(strings = {"0100000008", "0300000002", "050001ff00", "07", "0b", "0f0000000801ff", "10000000010200ff",
            "1400", "16000100020003", "1700000001000000010200ff", "180000"})
    void aRequestEndsWhereItSays(String pdu) {
        assertThat(HEX.formatHex(Padding.trimRequest(HEX.parseHex(pdu + "0000")))).isEqualTo(pdu);
        assertThat(HEX.formatHex(Padding.trimRequest(HEX.parseHex(pdu)))).isEqualTo(pdu);
    }

    @ParameterizedTest
    @ValueSource(strings = {"010100", "03020001", "050001ff00", "0700", "0b00000001", "1000000001", "16000100020003",
            "1800020000", "8302"})
    void aResponseEndsWhereItSays(String pdu) {
        assertThat(HEX.formatHex(Padding.trimResponse(HEX.parseHex(pdu + "0000")))).isEqualTo(pdu);
        assertThat(HEX.formatHex(Padding.trimResponse(HEX.parseHex(pdu)))).isEqualTo(pdu);
    }

    @Test
    void whatIsShortOrUnknownStays() {
        for (String pdu : new String[] {"", "03", "0304", "1800", "0f00", "4100ff", "2b0e0100"}) {
            byte[] bytes = HEX.parseHex(pdu);
            assertThat(Padding.trimRequest(bytes)).isSameAs(bytes);
            assertThat(Padding.trimResponse(bytes)).isSameAs(bytes);
        }
    }
}
