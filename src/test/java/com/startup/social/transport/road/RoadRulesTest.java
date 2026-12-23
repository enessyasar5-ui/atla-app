package com.startup.social.transport.road;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RoadRulesTest {

    private static final RoadRules RULES = new TurkishRoadRules("");

    @Test
    void motorwayByNumber_isNoStop() {
        assertTrue(isNoStop("MERGE", "İzmir Çevre Yolu/O-30/E87 girin"));
        assertTrue(isNoStop("STRAIGHT", "O-5 üzerinde devam edin"));
    }

    @Test
    void motorwayByWord_isNoStop() {
        assertTrue(isNoStop("NAME_CHANGE", "Kuzey Marmara Otoyolu yönünde devam edin"));
        assertTrue(isNoStop("MERGE", "Otobana girin"));
    }

    @Test
    void ramp_isNoStop() {
        assertTrue(isNoStop("RAMP_RIGHT", "Bornova yönündeki 12 çıkışına girin"));
        assertTrue(isNoStop("RAMP_LEFT", null));
    }

    @Test
    void stateRoadAndCityStreets_areAllowed() {
        // Kullanıcı kararı: D-yolları serbest
        assertFalse(isNoStop("MERGE", "İzmir-Çanakkale Yolu/D550 girin"));
        assertFalse(isNoStop("TURN_RIGHT", "Kumru Sk. yönünde sağa dönün"));
        assertFalse(isNoStop("TURN_LEFT", "Yüzbaşı İbrahim Hakkı Cd. yönünde sola dönün"));
    }

    /** Karar: Altınyol büyük bir yol, bir kısmı hızlı, bir kısmı cadde. Yasak değil, şüpheli. */
    @Test
    void altinyol_isUnclearAndNotForbidden() {
        assertEquals(RoadClass.DOUBTFUL, RULES.classify(new RouteStep(0, 0, "MERGE", "Altınyol Cd. yönünde ilerleyin")));
    }

    @Test
    void lettersBeforeO_doNotCountAsMotorwayNumber() {
        // "PO-12" ya da "BO-3" gibi bir ad otoyol sayılmamalı
        assertFalse(isNoStop("STRAIGHT", "PO-12 Sk. yönünde ilerleyin"));
    }

    private static boolean isNoStop(String maneuver, String instructions) {
        return RULES.classify(new RouteStep(0, 0, maneuver, instructions)) == RoadClass.NO_STOP;
    }
}
