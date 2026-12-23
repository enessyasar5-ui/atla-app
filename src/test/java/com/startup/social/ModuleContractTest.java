package com.startup.social;

import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import jakarta.persistence.Table;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * "Contract" bölümü gerçek kodla aynı olmalı. Modülü silip yeniden yazan yalnız bu sayfaya bakar:
 * eksik bir bağımlılık ya da adres, yeni sürümde eksik bir parça demektir.
 */
class ModuleContractTest {

    private static final Path MAIN = Path.of("src/main/java/com/startup/social");
    private static final String BASE = "com.startup.social.";
    /** Modülü olmayan uçlar. Adres araması service/GooglePlacesService'te, henüz sözleşmesi yok (docs/features/README.md). */
    private static final Set<String> NOBODY = Set.of("GET /api/features", "POST /api/client-errors", "POST /api/security/csp-report",
            "GET /api/places/autocomplete", "GET /api/places/reverse", "GET /api/places/{id}");
    /** Ulaşımın ortak soruları (şirket üyeliği, sürücü profili). Sayfası yok ama bağımlılık olarak yazılır. */
    private static final String SHARED = "transport/shared";
    private static final Map<String, String> PAGES = pages();

    @Test
    void needsAreTheModulesTheCodeUses() {
        Map<String, Set<String>> used = new TreeMap<>();
        PAGES.keySet().forEach(module -> used.put(module, new TreeSet<>()));
        for (JavaClass type : new ClassFileImporter().withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS).importPackages("com.startup.social")) {
            String from = moduleOf(type);
            if (from == null || from.equals(SHARED)) {
                continue;
            }
            for (Dependency dependency : type.getDirectDependenciesFromSelf()) {
                String to = moduleOf(dependency.getTargetClass());
                if (to != null && !to.equals(from)) {
                    used.get(from).add(to);
                }
            }
        }
        Map<String, Set<String>> written = new TreeMap<>();
        PAGES.forEach((module, page) -> written.put(module, names(line(page, "Needs")).stream()
                .map(name -> name.equals("shared") || PAGES.containsKey("transport/" + name) ? "transport/" + name : name)
                .collect(Collectors.toCollection(TreeSet::new))));
        assertEquals(text(used), text(written));
    }

    @Test
    void everyAddressIsOnOnePage() throws IOException {
        List<String> served = new ArrayList<>();
        JsonNode paths = new ObjectMapper().readTree(Files.readString(Path.of("docs/openapi.json"))).path("paths");
        paths.propertyStream().forEach(path -> path.getValue().propertyNames()
                .forEach(method -> served.add(method.toUpperCase() + " " + path.getKey().replaceAll("\\{[^}]+}", "{id}"))));
        List<String> wrong = new ArrayList<>();
        Map<String, String> claims = new TreeMap<>(); // adres ya da adresin başı -> modül
        PAGES.forEach((module, page) -> {
            for (String name : names(line(page, "HTTP"))) {
                if (name.contains("/api/")) {
                    String before = claims.put(name.replaceAll("\\{[^}]+}", "{id}"), module);
                    if (before != null) {
                        wrong.add(name + " iki sayfada: " + before + ", " + module);
                    }
                }
            }
        });
        // "/api/x" altındaki her şeyi üstlenir. Altında başkasının adresi varsa unutulan bir adres sessizce ona yazılır.
        claims.forEach((wide, module) -> claims.forEach((narrow, other) -> {
            if (wide.startsWith("/") && !other.equals(module) && narrow.substring(narrow.indexOf('/')).startsWith(wide + "/")) {
                wrong.add(module + ": " + wide + " altında " + other + " de var, adresleri tek tek yaz");
            }
        }));
        Set<String> useful = new TreeSet<>();
        for (String address : served) {
            String path = address.substring(address.indexOf(' ') + 1);
            String best = claims.containsKey(address) ? address : claims.keySet().stream()
                    .filter(claim -> claim.startsWith("/") && (path.equals(claim) || path.startsWith(claim + "/")))
                    .max((a, b) -> a.length() - b.length()).orElse(null);
            if (best != null) {
                useful.add(best);
            } else if (!NOBODY.contains(address)) {
                wrong.add("hiçbir sayfada yok: " + address);
            }
        }
        claims.forEach((claim, module) -> {
            if (!useful.contains(claim)) {
                wrong.add(module + " sayfasında var, sunucuda yok: " + claim);
            }
        });
        assertEquals("", String.join("\n", wrong));
    }

    @Test
    void everyTableHasOnePage() {
        Set<String> tables = new TreeSet<>();
        for (JavaClass type : new ClassFileImporter().importPackages("com.startup.social")) {
            if (type.isAnnotatedWith(Table.class)) {
                tables.add(type.getAnnotationOfType(Table.class).name());
            }
        }
        Map<String, String> owner = new TreeMap<>();
        List<String> wrong = new ArrayList<>();
        PAGES.forEach((module, page) -> {
            String line = line(page, "Tables?");
            if (line.startsWith("none") || module.equals("demo")) {
                return;
            }
            for (String table : names(line.split("\\. ")[0])) {
                String before = owner.put(table, module);
                if (before != null) {
                    wrong.add(table + " iki sayfada: " + before + ", " + module);
                }
            }
        });
        assertEquals(List.of(), wrong);
        assertEquals(tables, owner.keySet());
    }

    @Test
    void flagsAreTheOnesTheCodeAsksFor() throws IOException {
        Pattern asked = Pattern.compile("(?i)features?(?:Flags)?\\.(?:isEnabled|require)\\((?:\"([a-z-]+)\"|([A-Z_]+))\\)");
        Map<String, Set<String>> used = new TreeMap<>();
        Map<String, Set<String>> written = new TreeMap<>();
        for (String module : PAGES.keySet()) {
            Set<String> flags = new TreeSet<>();
            for (Path file : javaFiles(module)) {
                String code = Files.readString(file);
                Matcher found = asked.matcher(code);
                while (found.find()) {
                    flags.add(found.group(1) != null ? found.group(1) : constant(code, found.group(2)));
                }
            }
            used.put(module, flags);
            written.put(module, names(line(PAGES.get(module), "Flags?")));
        }
        assertEquals(text(used), text(written));
    }

    /** Her kuralın yanında onu koruyan test yazar. Testi yoksa bu da açıkça yazar: "not tested". */
    @Test
    void everyRuleSaysWhoGuardsIt() {
        List<String> wrong = new ArrayList<>();
        PAGES.forEach((module, page) -> page.split("## Must stay true")[1].split("\n## ")[0].lines()
                .filter(line -> line.startsWith("- "))
                .filter(line -> !Pattern.compile("`\\w+(IT|Test)`").matcher(line).find() && !line.contains("not tested"))
                .forEach(line -> wrong.add(module + ": " + line)));
        assertEquals("", String.join("\n", wrong));
    }

    private static String constant(String code, String name) {
        Matcher value = Pattern.compile("\\b" + name + "\\s*=\\s*\"([^\"]+)\"").matcher(code);
        return value.find() ? value.group(1) : name;
    }

    private static String moduleOf(JavaClass type) {
        String name = type.getPackageName();
        String module = name.startsWith(BASE) ? name.substring(BASE.length()).replace('.', '/') : "";
        return PAGES.containsKey(module) || module.equals(SHARED) ? module : null;
    }

    private static String text(Map<String, Set<String>> map) {
        return map.entrySet().stream().map(entry -> entry.getKey() + " -> " + String.join(", ", entry.getValue())).collect(Collectors.joining("\n"));
    }

    /** `- **Needs:** ...` satırının geri kalanı; yoksa boş. */
    private static String line(String page, String name) {
        Matcher line = Pattern.compile("(?m)^- \\*\\*" + name + ":\\*\\* (.*)$").matcher(page);
        return line.find() ? line.group(1).trim() : "";
    }

    private static Set<String> names(String line) {
        Set<String> names = new TreeSet<>();
        Matcher name = Pattern.compile("`([^`]+)`").matcher(line);
        while (name.find()) {
            names.add(name.group(1));
        }
        return names;
    }

    private static List<Path> javaFiles(String module) throws IOException {
        try (Stream<Path> files = Files.list(MAIN.resolve(module))) {
            return files.filter(file -> file.toString().endsWith(".java")).toList();
        }
    }

    private static Map<String, String> pages() {
        try (Stream<Path> files = Files.walk(MAIN)) {
            Map<String, String> pages = new TreeMap<>();
            for (Path file : files.filter(file -> file.endsWith("README.md")).toList()) {
                String module = MAIN.relativize(file.getParent()).toString().replace('\\', '/');
                String page = Files.readString(file).replace("\r\n", "\n");
                if (page.contains("## Contract")) {
                    pages.put(module, page);
                }
            }
            return pages;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
