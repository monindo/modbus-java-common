package com.monindo.protocol.modbus.snippets;

import static org.assertj.core.api.Assertions.assertThat;

import com.monindo.protocol.modbus.DecodeException;
import com.monindo.protocol.modbus.DiagnosticEvent;
import com.monindo.protocol.modbus.DiagnosticListener;
import com.monindo.protocol.modbus.ExceptionCode;
import com.monindo.protocol.modbus.FunctionCode;
import com.monindo.protocol.modbus.IntegerType;
import com.monindo.protocol.modbus.ModbusConnectionException;
import com.monindo.protocol.modbus.ModbusExceptionResponse;
import com.monindo.protocol.modbus.ModbusOverloadException;
import com.monindo.protocol.modbus.ModbusProtocolException;
import com.monindo.protocol.modbus.ModbusTimeoutException;
import com.monindo.protocol.modbus.RegisterValues;
import com.monindo.protocol.modbus.WordOrder;
import com.monindo.protocol.modbus.points.Point;
import com.monindo.protocol.modbus.points.PointMap;
import com.monindo.protocol.modbus.points.PointValue;
import com.monindo.protocol.modbus.points.ValueType;
import java.io.StringReader;
import com.monindo.protocol.modbus.serial.Parity;
import com.monindo.protocol.modbus.serial.SerialSettings;
import com.monindo.protocol.modbus.tls.ModbusTls;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletionException;
import org.junit.jupiter.api.Test;

/**
 * The code examples of the Javadoc. The Javadoc shows the regions between {@code @start} and {@code @end}; the
 * assertions after a region check what its comments say. A method without {@code @Test} only has to compile.
 */
class JavadocSnippetsTest {

    @Test
    void readTypedValues() {
        // @start region=read-typed-values
        // Four registers as a device sends them, low word first (CDAB).
        RegisterValues registers = RegisterValues.of(0x0000, 0x41A4, 0x0929, 0x0000);

        float temperature = registers.getFloat(0, WordOrder.CDAB);                           // 20.5
        BigDecimal energy = registers.getDecimal(2, IntegerType.UINT32, WordOrder.CDAB, 2);  // 23.45
        // @end
        assertThat(temperature).isEqualTo(20.5f);
        assertThat(energy).isEqualByComparingTo("23.45");
    }

    @Test
    void buildPoints() {
        // @start region=build-points
        Point temperature = Point.inputRegister("temperature", 0)
                .type(ValueType.INT16).scale(new BigDecimal("0.1")).measure("degC").build();
        Point energy = Point.holdingRegister("energy", 10)
                .type(ValueType.UINT32).wordOrder(WordOrder.CDAB).build();
        PointMap map = PointMap.of(temperature, energy);

        PointValue value = temperature.decode(RegisterValues.of(215));   // Decimal 21.5
        RegisterValues raw = energy.encode(PointValue.of(70_000));       // 0x1170, 0x0001
        // @end
        assertThat(map.size()).isEqualTo(2);
        assertThat(value).isEqualTo(PointValue.of(new BigDecimal("21.5")));
        assertThat(raw).isEqualTo(RegisterValues.of(0x1170, 0x0001));
    }

    @Test
    void registerBit() {
        // @start region=register-bit
        Point running = Point.holdingRegister("running", 7).bit(3).build();   // bit 3 of register 7
        PointValue on = running.decode(RegisterValues.of(0x0008));            // Bit true
        // @end
        assertThat(on).isEqualTo(PointValue.of(true));
    }

    @Test
    void readCsvMap() throws IOException {
        // @start region=read-csv-map
        String csv = """
                name,address,type,order,scale
                temperature,ir:0,int16,,0.1
                energy,40011,uint32,cdab,
                """;
        PointMap map = PointMap.readCsv(new StringReader(csv)).requireValid();
        // @end
        assertThat(map.find("energy").orElseThrow().address()).isEqualTo(10);
    }

    @Test
    void writeTypedValues() {
        // @start region=write-typed-values
        RegisterValues setpoints = RegisterValues.builder()
                .putFloat(21.5f, WordOrder.CDAB)                                      // 2 registers
                .putDecimal(new BigDecimal("-4.5"), IntegerType.INT16, WordOrder.ABCD, 1)  // 1 register: -45
                .putString("PUMP-1", 4, WordOrder.ABCD, StandardCharsets.US_ASCII)    // 4 registers
                .build();                                                              // 7 registers in all
        // @end
        assertThat(setpoints.size()).isEqualTo(7);
        assertThat(setpoints.getFloat(0, WordOrder.CDAB)).isEqualTo(21.5f);
        assertThat(setpoints.getInt16(2, WordOrder.ABCD)).isEqualTo(-45);
        assertThat(setpoints.getString(3, 4, WordOrder.ABCD, StandardCharsets.US_ASCII)).isEqualTo("PUMP-1");
    }

    /** The table of {@link WordOrder}: the registers that hold 0x12345678 in each order. */
    @Test
    void wordOrderTable() {
        assertThat(int32(WordOrder.ABCD)).containsExactly(0x1234, 0x5678);
        assertThat(int32(WordOrder.CDAB)).containsExactly(0x5678, 0x1234);
        assertThat(int32(WordOrder.BADC)).containsExactly(0x3412, 0x7856);
        assertThat(int32(WordOrder.DCBA)).containsExactly(0x7856, 0x3412);
    }

    private static int[] int32(WordOrder order) {
        return RegisterValues.builder().putInt32(0x12345678, order).build().toArray();
    }

    @Test
    void serialSettings() {
        // @start region=serial-settings
        SerialSettings line = SerialSettings.of(9600, Parity.NONE);  // 8 data bits, no parity, 2 stop bits
        Duration silence = line.interFrameDelay();                    // t3.5: 3.5 characters of 11 bits
        // @end
        assertThat(line).isEqualTo(new SerialSettings(9600, 8, Parity.NONE, 2));
        assertThat(silence).isEqualTo(Duration.ofNanos(4_010_415));
    }

    // Compiled only: it needs key stores.
    static ModbusTls tlsSettings(char[] password) throws IOException, GeneralSecurityException {
        // @start region=tls-settings
        KeyStore identity = KeyStore.getInstance("PKCS12");
        try (InputStream in = Files.newInputStream(Path.of("client.p12"))) {
            identity.load(in, password);  // the certificate chain and the private key of this side
        }
        KeyStore authority = KeyStore.getInstance("PKCS12");
        try (InputStream in = Files.newInputStream(Path.of("ca.p12"))) {
            authority.load(in, password);  // the authority that signs the certificates of the peers
        }
        ModbusTls tls = ModbusTls.builder()
                .identity(identity, password)
                .trust(authority)
                .build();
        // @end
        return tls;
    }

    @Test
    void listener() {
        List<String> lines = new ArrayList<>();
        // @start region=listener
        DiagnosticListener listener = event -> {
            if (event.type() == DiagnosticEvent.Type.TIMEOUT) {
                lines.add("no answer from " + event.peer() + ": " + event.detail());
            }
        };
        // @end
        listener.onEvent(new DiagnosticEvent(DiagnosticEvent.Type.TIMEOUT, "192.0.2.10:502", "no answer"));
        listener.onEvent(new DiagnosticEvent(DiagnosticEvent.Type.CONNECTED, "192.0.2.10:502", ""));
        assertThat(lines).containsExactly("no answer from 192.0.2.10:502: no answer");
    }

    // @start region=explain-failure
    static String explain(Throwable failure) {
        // join() wraps the failure of a stage in a CompletionException.
        Throwable cause = failure instanceof CompletionException wrapped ? wrapped.getCause() : failure;
        return switch (cause) {
            case ModbusExceptionResponse refused -> "the device refused: " + refused.exceptionCode().name();
            case ModbusTimeoutException timeout -> "no answer in time; a write can still have been done";
            case ModbusConnectionException lost -> "no connection";
            case ModbusOverloadException full -> "too many requests; nothing was sent";
            case ModbusProtocolException wrong -> "the answer does not match the request";
            case DecodeException bad -> "the answer is not valid Modbus: " + bad.reason();
            default -> "not a Modbus failure: " + cause;
        };
    }
    // @end

    @Test
    void explainFailure() {
        assertThat(explain(new CompletionException(new ModbusExceptionResponse(FunctionCode.READ_COILS,
                ExceptionCode.ILLEGAL_DATA_ADDRESS)))).isEqualTo("the device refused: IllegalDataAddress");
        assertThat(explain(new ModbusTimeoutException("t"))).startsWith("no answer in time");
        assertThat(explain(new ModbusConnectionException("c"))).isEqualTo("no connection");
        assertThat(explain(new ModbusOverloadException("o"))).startsWith("too many requests");
        assertThat(explain(new ModbusProtocolException("p"))).startsWith("the answer does not match");
        assertThat(explain(DecodeException.of(DecodeException.Reason.TRUNCATED, "d", new byte[0])))
                .endsWith("TRUNCATED");
        assertThat(explain(new IllegalStateException("x"))).startsWith("not a Modbus failure");
    }
}
