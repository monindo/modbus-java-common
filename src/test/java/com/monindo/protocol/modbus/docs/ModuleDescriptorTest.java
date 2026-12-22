package com.monindo.protocol.modbus.docs;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.lang.module.ModuleDescriptor;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** The JPMS boundary of this module: what it exports, what it requires, and nothing opened. */
class ModuleDescriptorTest {

    @Test
    void exportsAndRequiresAreAsDesigned() throws IOException {
        ModuleDescriptor d = ModuleChecks.descriptor("com.monindo.protocol.modbus.common");
        Set<String> siblings = Set.of("com.monindo.protocol.modbus.client", "com.monindo.protocol.modbus.server");
        Map<String, Set<String>> expected = Map.of(
                "com.monindo.protocol.modbus", Set.of(),
                "com.monindo.protocol.modbus.points", Set.of(),
                "com.monindo.protocol.modbus.serial", Set.of(),
                "com.monindo.protocol.modbus.tls", Set.of(),
                "com.monindo.protocol.modbus.codec", siblings,
                "com.monindo.protocol.modbus.transport", siblings);
        assertThat(ModuleChecks.exports(d)).isEqualTo(expected);
        ModuleChecks.closedAndPackagesComplete(d, Set.of("java.base"));
    }
}
