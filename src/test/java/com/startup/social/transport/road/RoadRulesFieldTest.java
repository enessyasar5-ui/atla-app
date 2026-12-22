package com.startup.social.transport.road;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * İzmir saha testi: 25 gerçek güzergâhın Google adımları (src/test/resources/izmir-routes.json,
 * scripts/izmir-route-fixtures.py ile çekildi) üzerinde güvenlik kuralları.
 * Ayrıca target/izmir-rota-raporu.md üretir: her rotanın her adımı ve sınıfı — insan gözüyle kontrol için.
 */
class RoadRulesFieldTest {

    private static final RoadRules RULES = new TurkishRoadRules("");

    private static final Pattern MOTORWAY = Pattern.compile("(^|[^\\p{L}\\d])O-\\d+|otoyol|otoban|çevre ?yolu",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern STRUCTURE = Pattern.compile("tünel|köprü|viyadük|geçit",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    @Test
    void izmirRoutesNeverAllowStopsOnMotorwaysRampsOrTunnels() throws Exception {
        JsonNode routes;
        try (InputStream in = getClass().getResourceAsStream("/izmir-routes.json")) {
            routes = new ObjectMapper().readTree(in);
        }
        List<String> violations = new ArrayList<>();
        StringBuilder report = new StringBuilder("# İzmir rota raporu — nerede yolcu alınabilir?\n\n")
                .append("Kaynak: `src/test/resources/izmir-routes.json` (Google Routes, ")
                .append(routes.size()).append(" rota). `RoadRulesFieldTest` üretir.\n\n")
                .append("Sınıflar: **YASAK** (otoyol/rampa/tünel…), **DURAK** (yalnız ESHOT durak cebinde), **ŞÜPHELİ** (yolcu isterse kendi seçer), ")
                .append("**CADDE** (serbest), **SOKAK** (son çare). Yanlış gördüğün satırı işaretle.\n");

        int stepCount = 0;
        for (JsonNode route : routes) {
            report.append("\n## ").append(route.path("name").asString()).append("\n\n| m | uzunluk | manevra | talimat | sınıf |\n|---|---|---|---|---|\n");
            int offset = 0;
            for (JsonNode step : route.path("steps")) {
                stepCount++;
                String maneuver = step.path("maneuver").asString(null);
                String instructions = step.path("instructions").asString("");
                int meters = step.path("meters").asInt();
                RoadClass roadClass = classify(maneuver, instructions, meters);

                String firstLine = instructions.split("\n")[0];
                boolean motorway = MOTORWAY.matcher(firstLine).find();
                boolean ramp = maneuver != null && maneuver.toUpperCase(Locale.ROOT).startsWith("RAMP_") && meters <= 600;
                boolean structure = STRUCTURE.matcher(firstLine).find();
                if ((motorway || ramp || structure) && roadClass != RoadClass.NO_STOP) {
                    violations.add(route.path("name").asString() + " @" + offset + "m: " + firstLine + " → " + roadClass);
                }
                report.append("| ").append(offset).append(" | ").append(meters).append(" | ").append(maneuver == null ? "-" : maneuver)
                        .append(" | ").append(firstLine.replace("|", "/")).append(" | ").append(label(roadClass)).append(" |\n");
                offset += meters;
            }
        }

        Path out = Path.of("target", "izmir-rota-raporu.md");
        Files.createDirectories(out.getParent());
        Files.writeString(out, report, StandardCharsets.UTF_8);

        assertTrue(stepCount > 200, "fixture should contain the 25 Izmir routes");
        assertTrue(violations.isEmpty(), "Motorway/ramp/tunnel steps classified as stoppable:\n" + String.join("\n", violations));
    }

    private static String label(RoadClass roadClass) {
        return switch (roadClass) {
            case NO_STOP -> "**YASAK**";
            case BUS_STOP_ONLY -> "DURAK";
            case DOUBTFUL -> "ŞÜPHELİ";
            case MAIN_STREET -> "CADDE";
            case SIDE_STREET -> "SOKAK";
        };
    }

    private static RoadClass classify(String maneuver, String instructions, double meters) {
        return RULES.classify(new RouteStep(0, meters, maneuver, instructions));
    }
}
