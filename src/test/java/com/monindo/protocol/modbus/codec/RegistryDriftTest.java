package com.monindo.protocol.modbus.codec;

import static org.assertj.core.api.Assertions.assertThat;

import com.monindo.protocol.modbus.ExceptionCode;
import com.monindo.protocol.modbus.FunctionCode;
import com.monindo.protocol.modbus.kb.Json;
import com.monindo.protocol.modbus.kb.Kb;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The constants of the code agree with the registries. */
class RegistryDriftTest {

    private static Map<String, Object> registry(String name) {
        return Json.object(Kb.fixture("registries/" + name + ".json"));
    }

    private static int number(Object value) {
        return Math.toIntExact((Long) value);
    }

    private static List<Integer> numbers(Object value) {
        return Json.array(value).stream().map(RegistryDriftTest::number).toList();
    }

    @Test
    void functionCodes() {
        Map<String, Object> registry = registry("function-codes");
        List<String> expected = Json.array(registry.get("function_codes")).stream().map(Json::object)
                .map(c -> number(c.get("code")) + " " + c.get("name") + " " + c.get("serial_only")).toList();
        assertThat(FunctionCode.defined().stream()
                .map(d -> d.code().value() + " " + d.name() + " " + d.serialOnly())).containsExactlyElementsOf(expected);
        for (Object range : Json.array(registry.get("user_defined_ranges"))) {
            assertThat(new FunctionCode(numbers(range).get(0)).isUserDefined()).isTrue();
            assertThat(new FunctionCode(numbers(range).get(1)).isUserDefined()).isTrue();
        }
    }

    @Test
    void quantityLimits() {
        Map<Integer, Map<String, Object>> limits = new LinkedHashMap<>();
        Json.array(registry("function-codes").get("function_codes")).stream().map(Json::object)
                .forEach(c -> limits.put(number(c.get("code")), Json.object(c.get("limits"))));
        assertThat(numbers(limits.get(1).get("quantity"))).containsExactly(1, Limits.READ_BITS_MAX);
        assertThat(numbers(limits.get(2).get("quantity"))).containsExactly(1, Limits.READ_BITS_MAX);
        assertThat(numbers(limits.get(3).get("quantity"))).containsExactly(1, Limits.READ_REGISTERS_MAX);
        assertThat(numbers(limits.get(4).get("quantity"))).containsExactly(1, Limits.READ_REGISTERS_MAX);
        assertThat(numbers(limits.get(15).get("quantity"))).containsExactly(1, Limits.WRITE_BITS_MAX);
        assertThat(numbers(limits.get(16).get("quantity"))).containsExactly(1, Limits.WRITE_REGISTERS_MAX);
        assertThat(numbers(limits.get(20).get("byte_count")))
                .containsExactly(Limits.READ_FILE_BYTES_MIN, Limits.READ_FILE_BYTES_MAX);
        assertThat(numbers(limits.get(21).get("byte_count")))
                .containsExactly(Limits.WRITE_FILE_BYTES_MIN, Limits.WRITE_FILE_BYTES_MAX);
        assertThat(numbers(limits.get(23).get("read_quantity"))).containsExactly(1, Limits.READ_REGISTERS_MAX);
        assertThat(numbers(limits.get(23).get("write_quantity"))).containsExactly(1, Limits.READ_WRITE_WRITE_MAX);
        assertThat(numbers(limits.get(24).get("fifo_count"))).containsExactly(0, Limits.FIFO_MAX);
    }

    @Test
    void sizeLimits() {
        Map<String, Object> limits = Json.object(registry("limits").get("limits"));
        assertThat(number(limits.get("pdu_max_bytes"))).isEqualTo(Limits.PDU_MAX);
        assertThat(number(limits.get("tcp_adu_max_bytes"))).isEqualTo(Limits.TCP_ADU_MAX);
        assertThat(number(limits.get("rtu_adu_max_bytes"))).isEqualTo(Limits.RTU_ADU_MAX);
        assertThat(number(limits.get("ascii_adu_max_chars"))).isEqualTo(Limits.ASCII_ADU_MAX);
        assertThat(number(limits.get("mbap_header_bytes"))).isEqualTo(Limits.MBAP_HEADER);
        assertThat(number(limits.get("tcp_port"))).isEqualTo(Limits.TCP_PORT);
        assertThat(number(limits.get("tls_port"))).isEqualTo(Limits.TLS_PORT);
        assertThat(numbers(limits.get("serial_slave_address"))).containsExactly(1, Limits.SERIAL_ADDRESS_MAX);
        assertThat(numbers(limits.get("file_record_number"))).containsExactly(0, Limits.FILE_RECORD_MAX);
    }

    @Test
    void exceptionCodesAndDiagnostics() {
        var codes = Json.array(registry("exception-codes").get("exception_codes")).stream().map(Json::object)
                .toList();
        for (Map<String, Object> code : codes) {
            assertThat(new ExceptionCode(number(code.get("code"))).name()).isEqualTo(code.get("name"));
        }
        long defined = java.util.stream.IntStream.range(0, 256).filter(i -> new ExceptionCode(i).isDefined()).count();
        assertThat(defined).isEqualTo(codes.size());

        Map<Integer, String> diagnostics = new LinkedHashMap<>();
        Json.array(registry("diagnostics").get("sub_functions")).stream().map(Json::object)
                .forEach(c -> diagnostics.put(number(c.get("code")), (String) c.get("name")));
        assertThat(DiagnosticsSubFunction.names()).isEqualTo(diagnostics);
    }
}
