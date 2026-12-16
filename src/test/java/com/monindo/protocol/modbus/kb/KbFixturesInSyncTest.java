package com.monindo.protocol.modbus.kb;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** The test copies are the files of the pinned knowledge base tag, and nobody edited them. */
class KbFixturesInSyncTest {

    @Test
    void copiesAgreeWithThePinnedTag() throws Exception {
        Path specs = Kb.requireKb().toAbsolutePath().getParent();
        String consumption = Files.readString(
                Kb.basedir().resolve("internal/modbus/knowledge-base-consumption.md"), StandardCharsets.UTF_8);
        Matcher pinned = Pattern.compile("kb-v[0-9][0-9.]*[0-9]").matcher(consumption);
        assertThat(pinned.find()).isTrue();
        List<String> problems = new ArrayList<>();
        int copies = 0;
        for (String line : Files.readAllLines(Kb.basedir().resolve("src/test/fixtures/MANIFEST.private"))) {
            if (line.startsWith("#")) {
                continue;
            }
            String[] f = line.split(" ");
            if (f[0].equals("kb_tag")) {
                assertThat(f[1]).isEqualTo(pinned.group());
                continue;
            }
            copies++;
            if (!sha(git(specs, "show", pinned.group() + ":" + f[2])).equals(f[0])) {
                problems.add("source differs from the manifest: " + f[2]);
            }
            if (!sha(Files.readAllBytes(Kb.basedir().resolve(f[3]))).equals(f[1])) {
                problems.add("copy differs from the manifest: " + f[3]);
            }
        }
        assertThat(problems).isEmpty();
        assertThat(copies).isPositive();
    }

    private static byte[] git(Path repository, String... arguments) throws IOException, InterruptedException {
        List<String> command = new ArrayList<>(List.of("git", "-C", repository.toString()));
        command.addAll(List.of(arguments));
        Process process = new ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.INHERIT).start();
        byte[] out = process.getInputStream().readAllBytes();
        assertThat(process.waitFor()).as(command.toString()).isZero();
        return out;
    }

    private static String sha(byte[] data) throws NoSuchAlgorithmException {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
    }
}
