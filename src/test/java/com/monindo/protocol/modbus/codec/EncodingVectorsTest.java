package com.monindo.protocol.modbus.codec;

import static com.monindo.protocol.modbus.codec.Samples.hex;
import static org.assertj.core.api.Assertions.assertThat;

import com.monindo.protocol.modbus.DataBytes;
import com.monindo.protocol.modbus.ExceptionCode;
import com.monindo.protocol.modbus.FunctionCode;
import com.monindo.protocol.modbus.UnitId;
import com.monindo.protocol.modbus.kb.Json;
import com.monindo.protocol.modbus.kb.Kb;
import com.monindo.protocol.modbus.kb.Requirement;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** The vectors of the standard, encoded and decoded in every frame format. */
class EncodingVectorsTest {

    private static final int TRANSACTION = 1;

    static Stream<Arguments> valid() {
        return vectors("valid");
    }

    static Stream<Arguments> invalid() {
        return vectors("invalid");
    }

    private static Stream<Arguments> vectors(String kind) {
        List<Object> list = Json.array(Json.object(Kb.fixture("regression/encoding-vectors.json")).get(kind));
        return list.stream().map(Json::object).map(v -> Arguments.of(v.get("id"), v));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("valid")
    @Requirement({"REQ-PDU-001", "REQ-PDU-003", "REQ-PDU-005", "REQ-MBAP-001", "REQ-MBAP-002", "REQ-MBAP-003",
        "REQ-RTU-001", "REQ-RTU-005", "REQ-ASC-001", "REQ-ASC-004", "REQ-BITS-002", "REQ-BITS-003",
        "REQ-BITS-008", "REQ-REG-001", "REQ-REG-002", "REQ-REG-005", "REQ-REG-006", "REQ-REG-010",
        "REQ-FILE-001", "REQ-FILE-004", "REQ-DIAG-001", "REQ-DIAG-002", "REQ-DIAG-009"})
    void validVector(String id, Map<String, Object> vector) {
        Map<String, Object> request = Json.object(vector.get("request"));
        Map<String, Object> response = Json.object(vector.get("response"));
        byte[] requestPdu = hex((String) request.get("pdu"));
        byte[] responsePdu = hex((String) response.get("pdu"));
        FunctionCode function = new FunctionCode(requestPdu[0] & 0xFF);

        ModbusRequest decodedRequest = PduCodec.decodeRequest(requestPdu);
        assertThat(PduCodec.encode(decodedRequest)).isEqualTo(requestPdu);
        ModbusResponse decodedResponse = PduCodec.decodeResponse(responsePdu, function);
        assertThat(PduCodec.encode(decodedResponse)).isEqualTo(responsePdu);

        frames(request, requestPdu);
        frames(response, responsePdu);
    }

    private static void frames(Map<String, Object> side, byte[] pdu) {
        byte[] tcp = hex((String) side.get("tcp"));
        UnitId tcpUnit = UnitId.TCP_DIRECT;
        assertThat(Mbap.encode(TRANSACTION, tcpUnit, pdu)).isEqualTo(tcp);
        Mbap.Frame frame = Mbap.decode(tcp);
        assertThat(frame.header().transactionId()).isEqualTo(TRANSACTION);
        assertThat(frame.header().protocolId()).isEqualTo(Mbap.PROTOCOL_ID);
        assertThat(frame.header().unitId()).isEqualTo(tcpUnit);
        assertThat(frame.pdu()).isEqualTo(DataBytes.of(pdu));

        SerialFrame serial = new SerialFrame(new UnitId(1), DataBytes.of(pdu));
        byte[] rtu = hex((String) side.get("rtu"));
        assertThat(RtuFramer.encode(serial.address(), pdu)).isEqualTo(rtu);
        assertThat(RtuFramer.decode(rtu)).isEqualTo(serial);
        byte[] ascii = ((String) side.get("ascii")).getBytes(StandardCharsets.US_ASCII);
        assertThat(AsciiFramer.encode(serial.address(), pdu)).isEqualTo(ascii);
        assertThat(AsciiFramer.decode(ascii)).isEqualTo(serial);
        assertThat(new AsciiDecoder().accept(ascii, 0, ascii.length)).containsExactly(serial);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalid")
    @Requirement({"REQ-PDU-006", "REQ-PDU-007", "REQ-PDU-008", "REQ-PDU-009", "REQ-BITS-005"})
    void invalidVector(String id, Map<String, Object> vector) {
        int expected = Math.toIntExact((Long) vector.get("exception"));
        assertThat(RequestValidator.validate(hex((String) vector.get("request"))))
                .contains(new ExceptionCode(expected));
    }
}
