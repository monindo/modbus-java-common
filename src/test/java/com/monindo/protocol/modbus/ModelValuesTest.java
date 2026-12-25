package com.monindo.protocol.modbus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ModelValuesTest {

    @Test
    void fileRanges() {
        new FileReference(1, 9999, 1);
        assertThatIllegalArgumentException().isThrownBy(() -> new FileReference(1, 9999, 2));
        assertThatIllegalArgumentException().isThrownBy(() -> new FileReference(1, -1, 1));
        assertThatIllegalArgumentException().isThrownBy(() -> new FileReference(1, 0, 0));
        assertThatIllegalArgumentException().isThrownBy(() -> new FileRecord(1, 0, RegisterValues.of()));
    }

    @Test
    void commEventAnswers() {
        new CommEventCounter(0xFFFF, 0xFFFF);
        new CommEventLog(0, 1, 1, DataBytes.of(new byte[64]));
        for (int[] bad : new int[][] {{1, 0}, {0, -1}, {0, 65536}}) {
            assertThatIllegalArgumentException().isThrownBy(() -> new CommEventCounter(bad[0], bad[1]));
        }
        for (int[] bad : new int[][] {{1, 0, 0, 0}, {0, -1, 0, 0}, {0, 65536, 0, 0}, {0, 0, -1, 0},
            {0, 0, 65536, 0}, {0, 0, 0, 65}}) {
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> new CommEventLog(bad[0], bad[1], bad[2], DataBytes.of(new byte[bad[3]])));
        }
    }

    @Test
    void failuresAndStatisticsKeepTheirContent() {
        for (ModbusException failure : new ModbusException[] {new ModbusTimeoutException("t"),
            new ModbusConnectionException("t"), new ModbusOverloadException("t"), new ModbusProtocolException("t")}) {
            assertThat(failure).hasMessage("t");
        }
        Map<Integer, Long> codes = new HashMap<>();
        Statistics statistics = new Statistics(0, 0, codes, Map.of(), 0, 0, 0);
        codes.put(1, 1L);
        assertThat(statistics.exceptionsByCode()).isEmpty();
    }

    @Test
    void failuresTellIfTheRequestCanHaveArrived() {
        assertThat(new ModbusTimeoutException("t").delivery()).isEqualTo(Delivery.UNKNOWN);
        assertThat(new ModbusTimeoutException("t").received()).isEmpty();
        assertThat(new ModbusConnectionException("t").delivery()).isEqualTo(Delivery.UNKNOWN);
        assertThat(new ModbusConnectionException("t", Delivery.NOT_SENT).delivery()).isEqualTo(Delivery.NOT_SENT);
        assertThat(new ModbusOverloadException("t").delivery()).isEqualTo(Delivery.NOT_SENT);
        assertThat(new ModbusProtocolException("t").tolerance()).isEmpty();
        assertThat(new ModbusProtocolException("t", Delivery.ANSWERED, "X").tolerance()).contains("X");
        assertThat(new ModbusExceptionResponse(FunctionCode.READ_COILS, ExceptionCode.ILLEGAL_DATA_ADDRESS)
                .delivery()).isEqualTo(Delivery.ANSWERED);
        DecodeException decode = DecodeException.tolerable(DecodeException.Reason.TRAILING_BYTES, "d", new byte[1],
                "TRAILING_BYTES");
        assertThat(decode.tolerance()).contains("TRAILING_BYTES");
        assertThat(decode.delivery()).isEqualTo(Delivery.ANSWERED);
        ModbusTimeoutException timeout = new ModbusTimeoutException("t", Delivery.UNKNOWN,
                java.util.Set.of(Received.WRONG_CHECK), null);
        assertThat(timeout.received()).containsExactly(Received.WRONG_CHECK);
        org.assertj.core.api.Assertions.assertThatExceptionOfType(UnsupportedOperationException.class)
                .isThrownBy(() -> timeout.received().clear());
        assertThat(new DiagnosticEvent(DiagnosticEvent.Type.TIMEOUT, "p", "d").unit()).isEmpty();
    }
}
