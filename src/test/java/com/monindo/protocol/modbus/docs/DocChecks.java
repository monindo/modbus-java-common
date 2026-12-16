package com.monindo.protocol.modbus.docs;

import static org.assertj.core.api.Assertions.assertThat;

import com.monindo.protocol.modbus.kb.Kb;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Documentation consistency checks, shared by the repositories through the modbus-common test-jar: every mandatory
 * document exists and is not trivial, docs/README.md or internal/README.md indexes it, relative links resolve inside
 * the repository, no document claims compliance or certification, and the public documents neither mention the
 * knowledge base nor point into internal/, which is left out of public releases.
 *
 * <p>In a public source release ({@link Kb#publicExport()}) the checks run on what the release contains.
 */
public final class DocChecks {

    private DocChecks() {
    }

    private static final Pattern LINK = Pattern.compile("\\]\\(([^)#\\s]+)(#[^)]*)?\\)");
    private static final Pattern CODE_PATH = Pattern.compile("`((?:src|config|docs|internal)/[A-Za-z0-9_./-]+)`");
    private static final Pattern CLAIM = Pattern.compile(
            "(?i)\\b(is|are|achieves?|meets?)\\s+(fully\\s+)?(IEC\\s*62443[- ]?[0-9-]*\\s+)?(compliant|certified)\\b"
                    + "|\\bSL-?4\\s+(compliant|certified)\\b");
    /** Mentions of the knowledge base, which is not public: its name, repository, versions, tiers and identifiers. */
    private static final Pattern KB_MENTION = Pattern.compile(
            "(?i)knowledge[ -]base|modbus-specs|\\bkb[-_ ]?v?[0-9]|\\bKB\\b|\\bTier\\s*[0-9]|\\bREQ-[A-Z0-9]+-[0-9]+|\\blab/");
    /** A path under internal/, of this repository or of a sibling, or the AGENTS.md file: neither is public. */
    private static final Pattern INTERNAL_REF = Pattern.compile(
            "(?:^|[\\s(`\\[])(?:\\.\\./)*(?:modbus-java-[a-z]+/)?(?:internal/|AGENTS\\.md)");

    private static final List<String> STATUSES = List.of("Implemented and verified",
            "Implemented but not verified", "Not implemented", "Not applicable", "Blocked by missing information");

    /** Each SEC-* table row of the given pages ends with one of the permitted statuses. */
    public static void securityStatusesAreKnown(List<String> pages) throws IOException {
        if (Kb.publicExport()) {
            return;
        }
        List<String> problems = new ArrayList<>();
        for (String page : pages) {
            int rows = 0;
            for (String line : Files.readAllLines(Kb.basedir().resolve(page), StandardCharsets.UTF_8)) {
                if (!line.startsWith("| SEC-")) {
                    continue;
                }
                rows++;
                String[] cells = line.split("\\|");
                if (!STATUSES.contains(cells[cells.length - 1].strip())) {
                    problems.add(page + " has an unknown status: " + cells[1].strip());
                }
            }
            if (rows == 0) {
                problems.add(page + " lists no security requirement");
            }
        }
        assertThat(problems).isEmpty();
    }

    /** The documents exist, are not trivial and are indexed by docs/README.md or internal/README.md. */
    public static void mandatoryDocumentsExistAndAreIndexed(List<String> mandatory) throws IOException {
        Path base = Kb.basedir();
        boolean publicExport = Kb.publicExport();
        String index = Files.readString(base.resolve("docs/README.md"), StandardCharsets.UTF_8);
        String internalIndex = publicExport ? ""
                : Files.readString(base.resolve("internal/README.md"), StandardCharsets.UTF_8);
        List<String> problems = new ArrayList<>();
        for (String doc : mandatory) {
            if (publicExport && exportIgnored(base, doc)) {
                continue;
            }
            Path p = base.resolve(doc);
            if (!Files.isRegularFile(p)) {
                problems.add("missing: " + doc);
                continue;
            }
            if (Files.size(p) < 600) {
                problems.add("trivial (under 600 bytes): " + doc);
            }
            if (doc.startsWith("docs/") && !doc.equals("docs/README.md")
                    && !index.contains(doc.substring("docs/".length()))) {
                problems.add("not in docs/README.md: " + doc);
            }
            if (doc.startsWith("internal/") && !doc.equals("internal/README.md")
                    && !internalIndex.contains(doc.substring("internal/".length()))) {
                problems.add("not in internal/README.md: " + doc);
            }
        }
        assertThat(problems).isEmpty();
    }

    /** Relative links and backquoted repository paths resolve, inside the repository; no compliance claim. */
    public static void linksAndPathsResolve() throws IOException {
        Path base = Kb.basedir();
        List<Path> docs = new ArrayList<>(List.of(base.resolve("README.md")));
        if (Files.isRegularFile(base.resolve("AGENTS.md"))) {
            docs.add(base.resolve("AGENTS.md"));
        }
        for (String root : List.of("CONTRIBUTING.md", "SECURITY.md")) {
            if (Files.isRegularFile(base.resolve(root))) {
                docs.add(base.resolve(root));
            }
        }
        docs.addAll(markdown(base.resolve("docs")));
        docs.addAll(markdown(base.resolve("internal")));
        List<String> problems = new ArrayList<>();
        for (Path doc : docs) {
            String text = Files.readString(doc, StandardCharsets.UTF_8);
            Matcher m = LINK.matcher(text);
            while (m.find()) {
                String target = m.group(1);
                if (target.startsWith("http") || target.startsWith("mailto:")) {
                    continue;
                }
                Path resolved = doc.getParent().resolve(target).normalize();
                if (!resolved.startsWith(base)) {
                    problems.add(base.relativize(doc) + " links outside the repository: " + target);
                } else if (!Files.exists(resolved)) {
                    problems.add(base.relativize(doc) + " links to missing " + target);
                }
            }
            Matcher c = CODE_PATH.matcher(text);
            while (c.find()) {
                String path = c.group(1);
                if (path.contains("*") || path.contains("<")) {
                    continue;
                }
                if (!Files.exists(base.resolve(path))) {
                    problems.add(base.relativize(doc) + " names missing path " + path);
                }
            }
            if (CLAIM.matcher(text).find()) {
                problems.add(base.relativize(doc) + " contains a compliance or certification claim");
            }
        }
        assertThat(problems).isEmpty();
    }

    /**
     * The public documents (README.md, CONTRIBUTING.md, SECURITY.md and every file under docs/) do not mention the
     * knowledge base and do not link to or name anything under internal/, nor link to a file that .gitattributes marks
     * {@code export-ignore}: none of these are in public releases.
     */
    public static void publicDocumentsStayPublic() throws IOException {
        Path base = Kb.basedir();
        List<Path> docs = new ArrayList<>(List.of(base.resolve("README.md")));
        for (String root : List.of("CONTRIBUTING.md", "SECURITY.md")) {
            if (Files.isRegularFile(base.resolve(root))) {
                docs.add(base.resolve(root));
            }
        }
        try (Stream<Path> s = Files.walk(base.resolve("docs"))) {
            s.filter(Files::isRegularFile).forEach(docs::add);
        }
        List<String> problems = new ArrayList<>();
        for (Path doc : docs) {
            String text = Files.readString(doc, StandardCharsets.UTF_8);
            Matcher kb = KB_MENTION.matcher(text);
            if (kb.find()) {
                problems.add(base.relativize(doc) + " mentions the knowledge base: " + kb.group());
            }
            Matcher link = LINK.matcher(text);
            while (link.find()) {
                Path resolved = doc.getParent().resolve(link.group(1)).normalize();
                if (resolved.startsWith(base.resolve("internal"))) {
                    problems.add(base.relativize(doc) + " links into internal/: " + link.group(1));
                } else if (resolved.startsWith(base) && !link.group(1).startsWith("http")
                        && exportIgnored(base, base.relativize(resolved).toString().replace('\\', '/'))) {
                    problems.add(base.relativize(doc) + " links to a file left out of public releases: "
                            + link.group(1));
                }
            }
            if (INTERNAL_REF.matcher(text).find()) {
                problems.add(base.relativize(doc) + " names a path under internal/ or AGENTS.md");
            }
        }
        assertThat(problems).isEmpty();
    }

    /**
     * {@code true} if .gitattributes marks the path {@code export-ignore}. Patterns are a path, or a directory with
     * a trailing {@code /} or {@code /**}, relative to the repository root. In a public release these paths do not
     * exist.
     */
    static boolean exportIgnored(Path base, String path) throws IOException {
        Path attributes = base.resolve(".gitattributes");
        List<String> patterns = new ArrayList<>();
        if (Files.isRegularFile(attributes)) {
            for (String line : Files.readAllLines(attributes, StandardCharsets.UTF_8)) {
                String[] f = line.strip().split("\\s+");
                if (f.length >= 2 && !f[0].startsWith("#") && List.of(f).contains("export-ignore")) {
                    String p = f[0].startsWith("/") ? f[0].substring(1) : f[0];
                    patterns.add(p.endsWith("/**") ? p.substring(0, p.length() - 2) : p); // dir/** = dir/
                }
            }
        } else {
            patterns.addAll(List.of("internal/", "AGENTS.md")); // a public release has no .gitattributes
        }
        for (String p : patterns) {
            if (p.endsWith("/") ? path.startsWith(p) || path.equals(p.substring(0, p.length() - 1)) : path.equals(p)) {
                return true;
            }
        }
        return false;
    }

    private static List<Path> markdown(Path dir) throws IOException {
        if (!Files.isDirectory(dir)) {
            return List.of();
        }
        try (Stream<Path> s = Files.walk(dir)) {
            return s.filter(p -> p.toString().endsWith(".md")).toList();
        }
    }
}
