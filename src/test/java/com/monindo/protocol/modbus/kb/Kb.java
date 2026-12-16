package com.monindo.protocol.modbus.kb;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Assumptions;

/** Locates the repository under test, the test copies of the knowledge base and the knowledge base itself. */
public final class Kb {

    private Kb() {
    }

    /** {@code true} in a public source release, which leaves out {@code internal/}. */
    public static boolean publicExport() {
        return !Files.isDirectory(basedir().resolve("internal"));
    }

    /** Skips the calling test in a public source release. */
    public static void assumePrivateTree(String what) {
        Assumptions.assumeFalse(publicExport(), what + " is not part of the public source release");
    }

    public static Path basedir() {
        return Path.of(System.getProperty("modbus.basedir", ".")).toAbsolutePath().normalize();
    }

    /**
     * The knowledge base directory. A missing knowledge base fails the test, unless the build sets
     * {@code -Dmodbus.kb.optional=true}, which skips it.
     */
    public static Path requireKb() {
        assumePrivateTree("the knowledge base check");
        Path kb = Path.of(System.getProperty("modbus.kb.dir", "../modbus-specs/knowledge-base")).normalize();
        if (!Files.isDirectory(kb)) {
            if (Boolean.parseBoolean(System.getProperty("modbus.kb.optional"))) {
                Assumptions.abort("no knowledge base at " + kb + " (-Dmodbus.kb.optional=true)");
            }
            Assertions.fail("no knowledge base at " + kb + "; set -Dmodbus.kb.dir or -Dmodbus.kb.optional=true");
        }
        return kb;
    }

    /** A JSON copy from {@code src/test/resources/fixtures/}. */
    public static Object fixture(String name) {
        String resource = "/fixtures/" + name;
        try (InputStream in = Objects.requireNonNull(Kb.class.getResourceAsStream(resource), resource)) {
            return Json.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
