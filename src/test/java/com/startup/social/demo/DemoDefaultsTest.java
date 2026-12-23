package com.startup.social.demo;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Demo hesaplarının parolasını herkes bilir: ayar yazılmadıysa kapalı olmalı. */
class DemoDefaultsTest {

    @Test
    void demoDataIsOffUnlessSomebodyAsksForIt() throws IOException {
        List<String> switches = Files.readAllLines(Path.of("src/main/resources/application.properties")).stream()
                .filter(line -> line.startsWith("app.seed.")).toList();
        assertEquals(3, switches.size());
        assertTrue(switches.stream().allMatch(line -> line.endsWith(":false}")), switches.toString());
    }
}
