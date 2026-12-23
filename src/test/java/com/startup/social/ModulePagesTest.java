package com.startup.social;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Her modülün sayfası (README.md) koda uymalı: silip yeniden yazan kişi ya da yapay zekâ önce onu okur.
 * Sayfada adı geçen sınıf, test, tablo, hata kodu ya da bayrak kodda yoksa sayfa yalan söylüyordur.
 */
class ModulePagesTest {

    private static final Path MAIN = Path.of("src/main/java/com/startup/social");
    private static final Path TESTS = Path.of("src/test/java");
    private static final Path FEATURES = Path.of("docs/features/README.md");
    private static final List<String> PARTS = List.of("**Purpose.**", "## How it should work", "## Contract", "## Must stay true",
            "## Delete and rewrite when", "## Don't delete when", "## Known gaps");
    private static final Pattern NAME = Pattern.compile("`([^`\\n]+)`");
    /** Kod olmayan paketler: ayar, veri taşıyan sınıflar ve birden çok modüle hizmet eden uçlar. */
    private static final Set<String> NOT_MODULES = Set.of("config", "controller", "dto", "entity", "exception", "repository",
            "security", "service", "transport/shared");

    @Test
    void everyModuleHasAPageWithTheSameParts() throws IOException {
        for (String module : modules()) {
            Path page = MAIN.resolve(module).resolve("README.md");
            assertTrue(Files.exists(page), module + " modülünün sayfası yok");
            String text = Files.readString(page);
            int last = -1;
            for (String part : PARTS) {
                int at = text.indexOf(part);
                assertTrue(at > last, module + ": '" + part + "' yok ya da sırası yanlış");
                last = at;
            }
        }
    }

    /** Taşınan ya da silinen bir belgenin adresi başka bir sayfada kalmasın. */
    @Test
    void everyLinkBetweenThePagesWorks() throws IOException {
        List<Path> pages = new ArrayList<>(List.of(Path.of("README.md"), Path.of("AGENTS.md"), Path.of("ARCHITECTURE.md"), Path.of("frontend/README.md")));
        for (Path folder : List.of(Path.of("docs"), MAIN, Path.of("frontend/src"), Path.of("e2e/screens"))) {
            try (Stream<Path> files = Files.walk(folder)) {
                files.filter(file -> file.toString().endsWith(".md")).filter(file -> !file.startsWith(Path.of("docs/archive"))).forEach(pages::add);
            }
        }
        List<String> broken = new ArrayList<>();
        for (Path page : pages) {
            Matcher link = Pattern.compile("]\\(([^)#\\s]+)[^)]*\\)").matcher(Files.readString(page));
            while (link.find()) {
                String target = link.group(1);
                if (!target.contains(":") && !Files.exists(page.toAbsolutePath().getParent().resolve(target).normalize())) {
                    broken.add(page + " -> " + target);
                }
            }
        }
        assertEquals(List.of(), broken);
    }

    /** Tek seferde silinip yeniden yazılabilecek kadar küçük. Büyüyen dosyayı satırdan değil, sorumluluktan böl. */
    @Test
    void noFileIsTooLongToWriteAgainInOneGo() throws IOException {
        List<String> tooLong = new ArrayList<>();
        try (Stream<Path> files = Files.walk(MAIN)) {
            for (Path file : files.filter(file -> file.toString().endsWith(".java")).toList()) {
                long lines = Files.readString(file).lines().count();
                if (lines > 400) {
                    tooLong.add(file.getFileName() + ": " + lines);
                }
            }
        }
        assertEquals(List.of(), tooLong);
    }

    @Test
    void theMapListsEveryModuleAndNothingElse() throws IOException {
        Set<String> listed = new TreeSet<>();
        Matcher row = Pattern.compile("(?m)^\\| [^|`]+ \\| `([a-z/]+)` \\|").matcher(Files.readString(FEATURES));
        while (row.find()) {
            listed.add(row.group(1));
        }
        assertEquals(modules(), listed);
    }

    @Test
    void everyNameOnAPageExists() throws IOException {
        Set<String> classes = names(Path.of("src"), ".java");
        String code = read(MAIN, ".java") + read(TESTS, ".java") + read(Path.of("src/main/resources"), ".sql")
                + read(Path.of("src/main/resources"), ".properties") + read(Path.of("frontend/src"), ".ts", ".tsx");
        String settings = code.replaceAll("[.-]", "_").toUpperCase(Locale.ROOT); // app.x.y-z ayarı ortamda APP_X_Y_Z diye yazılır
        List<String> wrong = new ArrayList<>();
        for (String module : modules()) {
            Matcher name = NAME.matcher(Files.readString(MAIN.resolve(module).resolve("README.md")));
            while (name.find()) {
                String found = name.group(1);
                boolean known = true;
                if (found.matches("[A-Z][A-Za-z]+(IT|Test)")) {
                    known = classes.contains(found);
                } else if (found.startsWith("frontend/") || found.startsWith("src/")) {
                    known = Files.exists(Path.of(found));
                } else if (found.matches("(transport|feature)/[a-z]+")) {
                    known = Files.isDirectory(MAIN.resolve(found));
                } else if (found.matches("[A-Z][A-Za-z]+|[A-Z][A-Z_]+[A-Z]|[a-z]+(_[a-z]+)+")) { // sınıf, hata kodu/ayar, tablo
                    known = classes.contains(found) || Pattern.compile("\\b" + found + "\\b").matcher(found.startsWith("APP_") ? settings : code).find();
                }
                if (!known) {
                    wrong.add(module + ": " + found);
                }
            }
        }
        assertEquals(List.of(), wrong);
    }

    /** İçinde kod olan her paket bir modüldür; yeni paket açan, sayfasını da yazar. */
    private static Set<String> modules() throws IOException {
        try (Stream<Path> files = Files.walk(MAIN)) {
            return files.filter(file -> file.toString().endsWith(".java"))
                    .map(file -> MAIN.relativize(file.getParent()).toString().replace('\\', '/'))
                    .filter(name -> !name.isEmpty() && !NOT_MODULES.contains(name))
                    .collect(Collectors.toCollection(TreeSet::new));
        }
    }

    private static Set<String> names(Path root, String ending) throws IOException {
        try (Stream<Path> files = Files.walk(root)) {
            return files.map(file -> file.getFileName().toString()).filter(name -> name.endsWith(ending))
                    .map(name -> name.substring(0, name.length() - ending.length())).collect(Collectors.toSet());
        }
    }

    private static String read(Path root, String... endings) throws IOException {
        StringBuilder text = new StringBuilder();
        try (Stream<Path> files = Files.walk(root)) {
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                if (Stream.of(endings).anyMatch(file.toString()::endsWith)) {
                    text.append(Files.readString(file)).append('\n');
                }
            }
        }
        return text.toString();
    }
}
