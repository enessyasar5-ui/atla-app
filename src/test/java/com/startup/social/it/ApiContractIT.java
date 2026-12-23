package com.startup.social.it;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Sunucunun verdiği API ile docs/openapi.json aynı olmalı. Telefondaki uygulama hemen güncellenmez:
 * bir alanın adı fark edilmeden değişirse eski sürümü kullananların uygulaması bozulur.
 */
class ApiContractIT extends ApiIT {

    private static final Path CONTRACT = Path.of("docs", "openapi.json");
    private static final Path CURRENT = Path.of("target", "openapi.json");

    @Test
    void theApiIsTheOneInTheContract() throws Exception {
        Response docs = get("/v3/api-docs", DEMO);
        assertEquals(200, docs.status(), docs.raw());
        ObjectNode api = (ObjectNode) docs.body();
        api.remove("servers"); // test sunucusunun rastgele portu
        String current = JsonMapper.builder().enable(SerializationFeature.INDENT_OUTPUT).build()
                .writeValueAsString(api).replace("\r\n", "\n") + "\n";
        Files.writeString(CURRENT, current);

        assertTrue(Files.exists(CONTRACT) && JSON.readTree(Files.readString(CONTRACT)).equals(JSON.readTree(current)),
                "API değişti. İstediğin buysa target/openapi.json dosyasını (CI'da 'openapi' dosyası) docs/openapi.json yerine koy. "
                        + "Bir alanı silmek ya da adını değiştirmek eski uygulamaları bozar: önce yenisini ekle, eskisini sonra sil.");
    }
}
