package com.monindo.protocol.modbus.kb;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** The requirement checks that every repository runs on its own tests, shared through the test-jar. */
public final class RequirementChecks {

    private static final Pattern ROW = Pattern.compile("(?m)^\\| (SEC-[A-Z]+-\\d{3}) \\|.*\\| ([^|]+) \\|$");

    private RequirementChecks() {
    }

    /** The requirement identifiers of the tests exist; the tests cover every mandatory one. */
    public static void knowledgeBaseIdentifiersExist(List<String> mandatory) throws IOException {
        Path kb = Kb.requireKb();
        Object document = Json.parse(Files.readString(kb.resolve("requirements/requirements.json")));
        var known = Json.array(Json.object(document).get("requirements")).stream()
                .map(r -> (String) Json.object(r).get("id")).collect(Collectors.toSet());
        var matrix = scan();
        assertThat(matrix.keySet().stream().filter(id -> id.startsWith("REQ-"))).isSubsetOf(known);
        assertThat(matrix.keySet()).containsAll(mandatory);
    }

    /** Every identifier that a test carries is listed, and every verified one has a test. */
    public static void securityIdentifiersAgree() throws IOException {
        Kb.assumePrivateTree("the security requirement list");
        String page = Files.readString(Kb.basedir().resolve("internal/security/SECURITY_REQUIREMENTS.md"),
                StandardCharsets.UTF_8);
        Matcher row = ROW.matcher(page);
        var listed = new HashSet<String>();
        var verified = new HashSet<String>();
        while (row.find()) {
            listed.add(row.group(1));
            if (row.group(2).strip().equals("Implemented and verified")) {
                verified.add(row.group(1));
            }
        }
        var tested = scan().keySet().stream().filter(id -> id.startsWith("SEC-")).toList();
        assertThat(listed).containsAll(tested);
        assertThat(tested).containsAll(verified);
    }

    /** The committed matrix agrees with the sources; {@code -Dmodbus.matrix.write=true} writes it. */
    public static void matrixIsUpToDate(String artifact) throws IOException {
        Kb.assumePrivateTree("the coverage matrix");
        Path page = Kb.basedir().resolve("internal/modbus/requirement-coverage.md");
        String expected = RequirementMatrix.markdown(artifact, scan());
        if (Boolean.getBoolean("modbus.matrix.write")) {
            Files.createDirectories(page.getParent());
            Files.writeString(page, expected, StandardCharsets.UTF_8);
        }
        assertThat(Files.readString(page, StandardCharsets.UTF_8))
                .as("run mvn verify -Dmodbus.matrix.write=true").isEqualTo(expected);
    }

    private static SortedMap<String, SortedSet<String>> scan() throws IOException {
        return RequirementMatrix.scan(Kb.basedir().resolve("src/test/java"));
    }
}
