package com.startup.social.transport.road;

import org.junit.jupiter.api.Test;

import java.util.List;

import static com.startup.social.transport.road.RoadClass.BUS_STOP_ONLY;
import static com.startup.social.transport.road.RoadClass.DOUBTFUL;
import static com.startup.social.transport.road.RoadClass.MAIN_STREET;
import static com.startup.social.transport.road.RoadClass.NO_STOP;
import static com.startup.social.transport.road.RoadClass.SIDE_STREET;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Talimatlar, 2026-11-30'da Google Routes API'den alınmış gerçek İzmir rotalarından (languageCode=tr). */
class RoadRulesIzmirTest {

    private static final RoadRules RULES = new TurkishRoadRules("");

    @Test
    void motorwaysRampsTunnels_areHardNoStop() {
        assertEquals(NO_STOP, classify("MERGE", "İzmir Çevre Yolu/O-30/E87 girin", 27_856));
        assertEquals(NO_STOP, classify("RAMP_RIGHT", "Bornova/Çevreyolu yönünde O-30/E87 girmek için hafif sağa yönelin", 13_741));
        assertEquals(NO_STOP, classify("STRAIGHT", "Otogar/Havalimanı/Çeşme/Aydın yönündeki rampadan Isparta - İzmir Yolu/O-30/E87  girin", 11_120));
        assertEquals(NO_STOP, classify("RAMP_RIGHT", "Mersinli/Adliye/Bayraklı/3. Sanayi çıkışına girin", 496));
        assertEquals(NO_STOP, classify("ROUNDABOUT_RIGHT", "Döner kavşaktan Konak Tüneli yönündeki 1. çıkışa girin", 2_014));
        assertEquals(NO_STOP, classify("MERGE",
                "Ankara Cd./Isparta - İzmir Yolu/Sivrihisar - Afyon - İzmir Yolu/İstanbul - İzmir Otoyolu/D300 girin", 3_864));
    }

    @Test
    void expresswaysAndIntercityStateRoads_allowOnlyBusStops() {
        // Altınyol: Google "Anadolu Cd./D550" diyor ama 5.3 km kavşaksız tek adım
        assertEquals(DOUBTFUL, classify("TURN_LEFT",
                "Anadolu Cd./D550 üzerinde kalmak için soldan ilerleyin\nD550 boyunca ilerleyin", 5_301));
        assertEquals(BUS_STOP_ONLY, classify("TURN_LEFT", "İzmir-Çanakkale Yolu/D550 üzerinde kalmak için soldan ilerleyin", 3_773));
        assertEquals(BUS_STOP_ONLY, classify("TURN_LEFT", "Yeşildere Cd./D300/D550 üzerinde kalmak için soldan ilerleyin", 790));
        assertEquals(BUS_STOP_ONLY, classify("TURN_LEFT",
                "Isparta - İzmir Yolu/Mürselpaşa Blv/Sivrihisar - Afyon - İzmir Yolu/D300/D550 üzerinde devam etmek için", 1_896));
        // Altınyol'a Bostanlı/Karşıyaka'dan şerit birleşmesiyle giriş
        assertEquals(DOUBTFUL, classify("TURN_RIGHT", "Altınyol Cd. yönünde sağa dönün", 900));
        assertEquals(DOUBTFUL, classify("MERGE", "Anadolu Cd./D550 girin", 1_461));
        // Ankara Caddesi ana şeritleri (yan yol serbest)
        assertEquals(BUS_STOP_ONLY, classify("TURN_SLIGHT_LEFT",
                "Ankara Cd./Sivrihisar - Afyon - İzmir Yolu/D300/E96 yönünde hafif sola yönelin", 18));
        // Şehir içi D-yolu caddeleri (otobüs duraklı) serbest kalır
        assertEquals(MAIN_STREET, classify("STRAIGHT", "Yeşillik Cd./D300/D550 boyunca ilerlemek için düz devam edin", 912));
        assertEquals(MAIN_STREET, classify("STRAIGHT", "Akçay Cd./D550 boyunca ilerlemek için düz devam edin", 1_247));
    }

    @Test
    void cityAvenuesAndServiceRoads_areMainStreets() {
        // Karşıyaka içindeki Anadolu Caddesi: kısa adımlar, otobüs durakları var
        assertEquals(MAIN_STREET, classify("STRAIGHT", "Anadolu Cd./D550 boyunca ilerlemek için düz devam edin", 1_677));
        assertEquals(MAIN_STREET, classify("DEPART", "Anadolu Cd./D550 yönünden 6271. Sk. konumuna doğru Güneydoğu yönünde ilerleyin", 1_480));
        assertEquals(MAIN_STREET, classify("MERGE", "Ankara Cd. Yanyolu girin", 2_177));
        assertEquals(MAIN_STREET, classify("TURN_LEFT", "Yalı Blv. yönünde sola dönün", 1_485));
        assertEquals(MAIN_STREET, classify("NAME_CHANGE", "Mustafa Kemal Sahil Blv. yönünde devam edin", 4_314));
    }

    @Test
    void namedSideStreets_areTheLastChoice() {
        assertEquals(SIDE_STREET, classify("TURN_RIGHT", "295. Sk. yönünde sağa dönün", 108));
        assertEquals(SIDE_STREET, classify("TURN_RIGHT", "Şht. Üsteğmen Ahmet Konuksever Sokağı yönünde sağa dönün", 280));
        assertEquals(SIDE_STREET, classify("DEPART", "Kumru Çk. yönünden Kumru Sk. konumuna doğru Kuzey yönünde ilerleyin", 30));
    }

    /** Şüphede "durma": 25 İzmir rotasında 57 adım böyleydi ve eskiden ara sokak sayılıyordu. */
    @Test
    void roadsWithoutAKnownType_areDoubtful() {
        assertEquals(DOUBTFUL, classify("TURN_RIGHT", "Sağa dönün", 489));
        assertEquals(DOUBTFUL, classify("DEPART", "Güney yönünde ilerleyin", 200));
        assertEquals(DOUBTFUL, classify("TURN_RIGHT", null, 100));
        assertEquals(DOUBTFUL, classify("MERGE", "Mavisehir-Bostanli-Karsiyaka Çıkışı-KN girin", 438));
    }

    @Test
    void longRampOntoCityBoulevard_blocksOnlyTheRampHead() {
        // "Mustafa Kemal Sahil Blv. yönündeki rampaya girin" 4.2 km: rampa başı yasak, bulvarın devamı serbest
        List<RouteStep> steps = List.of(
                new RouteStep(0, 1_000, "DEPART", "Yalı Blv. yönünde ilerleyin"),
                new RouteStep(1_000, 5_228, "STRAIGHT", "Mustafa Kemal Sahil Blv. yönündeki rampaya girin"));
        List<NoStopRange> ranges = RULES.ranges(steps, 5_228);

        assertTrue(blocked(ranges, 1_300), "rampa başı yasak");
        assertTrue(!blocked(ranges, 3_000), "bulvarın devamı serbest");
    }

    @Test
    void ranges_keepHardBusOnlyAndSideKindsApart() {
        List<RouteStep> steps = List.of(
                new RouteStep(0, 300, "DEPART", "1671. Sk. yönünden 1691. Sk. konumuna doğru ilerleyin"),
                new RouteStep(300, 1_800, "TURN_LEFT", "Anadolu Cd./D550 yönünde sola dönün"),
                new RouteStep(1_800, 7_100, "TURN_LEFT", "Anadolu Cd./D550 üzerinde kalmak için soldan ilerleyin"),
                new RouteStep(7_100, 7_855, "RAMP_RIGHT", "Çevreyolu/Bornova/Manisa/Uşak yönündeki rampaya girin"),
                new RouteStep(7_855, 8_000, "TURN_RIGHT", "295. Sk. yönünde sağa dönün"));
        List<NoStopRange> ranges = RULES.ranges(steps, 8_000);

        assertEquals(NoStopRange.Kind.SIDE_STREET, kindAt(ranges, 150));
        assertEquals(null, kindAt(ranges, 1_000)); // Karşıyaka içi Anadolu Cd.: ana cadde
        assertEquals(NoStopRange.Kind.DOUBTFUL, kindAt(ranges, 4_000)); // Altınyol
        assertTrue(blocked(ranges, 4_000), "uygulama kendisi Altınyol'da durak seçmez");
        assertEquals(NoStopRange.Kind.NO_STOP, kindAt(ranges, 7_400)); // rampa
        assertTrue(blocked(ranges, 300), "dönüş noktası (kavşak) yasak");
    }

    private static boolean blocked(List<NoStopRange> ranges, double offset) {
        return ranges.stream().anyMatch(range -> range.blocksGeneralStops() && range.contains(offset));
    }

    /** O noktadaki en kısıtlayıcı tür (NO_STOP > BUS_STOP_ONLY > DOUBTFUL > SIDE_STREET), yoksa null. */
    private static NoStopRange.Kind kindAt(List<NoStopRange> ranges, double offset) {
        return ranges.stream().filter(range -> range.contains(offset)).map(NoStopRange::kind)
                .min(Enum::compareTo).orElse(null);
    }

    private static RoadClass classify(String maneuver, String instructions, double meters) {
        return RULES.classify(new RouteStep(0, meters, maneuver, instructions));
    }
}
