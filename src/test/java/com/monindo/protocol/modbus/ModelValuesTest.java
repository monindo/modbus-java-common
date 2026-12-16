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
}
