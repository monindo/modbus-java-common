package com.monindo.protocol.modbus.kb;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Builds the requirement-to-test matrix of a repository from the {@link Requirement} annotations in its tests. */
public final class RequirementMatrix {

    private static final Pattern ANNOTATION =
            Pattern.compile("(?m)^\\s*@Requirement\\(\\s*\\{?([^)}]*)\\}?\\s*\\)");
    private static final Pattern MEMBER = Pattern.compile("\\b(?:void|class|record)\\s+(\\w+)");
    private static final Pattern ID = Pattern.compile("\"([^\"]+)\"");

    private RequirementMatrix() {
    }

    /** Requirement identifier to the tests that carry it, as {@code Class} or {@code Class.method}. */
    public static SortedMap<String, SortedSet<String>> scan(Path testSources) throws IOException {
        SortedMap<String, SortedSet<String>> matrix = new TreeMap<>();
        try (Stream<Path> files = Files.walk(testSources)) {
            for (Path file : files.filter(p -> p.toString().endsWith(".java")).sorted().toList()) {
                String text = Files.readString(file, StandardCharsets.UTF_8);
                String type = file.getFileName().toString().replace(".java", "");
                Matcher annotation = ANNOTATION.matcher(text);
                while (annotation.find()) {
                    Matcher member = MEMBER.matcher(text);
                    if (!member.find(annotation.end())) {
                        continue;
                    }
                    String test = member.group(1).equals(type) ? type : type + "." + member.group(1);
                    Matcher id = ID.matcher(annotation.group(1));
                    while (id.find()) {
                        matrix.computeIfAbsent(id.group(1), k -> new TreeSet<>()).add(test);
                    }
                }
            }
        }
        return matrix;
    }

    public static String markdown(String artifact, Map<String, SortedSet<String>> matrix) {
        return "# Requirement coverage of " + artifact + "\n\n"
                + "Reference. `RequirementCoverageTest` generates this page from the test sources. Do not edit it. To\n"
                + "write it again, run `mvn verify -Dmodbus.matrix.write=true`.\n\n"
                + "| Requirement | Tests |\n|---|---|\n"
                + matrix.entrySet().stream()
                        .map(e -> "| " + e.getKey() + " | " + String.join(", ", e.getValue()) + " |\n")
                        .collect(Collectors.joining());
    }
}
