package com.startup.social.transport.road;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RoadClassifierTest {

    @Test
    void motorwayByNumber_isNoStop() {
        assertTrue(RoadClassifier.isNoStopStep("MERGE", "İzmir Çevre Yolu/O-30/E87 girin"));
        assertTrue(RoadClassifier.isNoStopStep("STRAIGHT", "O-5 üzerinde devam edin"));
    }

    @Test
    void motorwayByWord_isNoStop() {
        assertTrue(RoadClassifier.isNoStopStep("NAME_CHANGE", "Kuzey Marmara Otoyolu yönünde devam edin"));
        assertTrue(RoadClassifier.isNoStopStep("MERGE", "Otobana girin"));
    }

    @Test
    void ramp_isNoStop() {
        assertTrue(RoadClassifier.isNoStopStep("RAMP_RIGHT", "Bornova yönündeki 12 çıkışına girin"));
        assertTrue(RoadClassifier.isNoStopStep("RAMP_LEFT", null));
    }

    @Test
    void stateRoadAndCityStreets_areAllowed() {
        // Kullanıcı kararı: D-yolları serbest
        assertFalse(RoadClassifier.isNoStopStep("MERGE", "İzmir-Çanakkale Yolu/D550 girin"));
        assertFalse(RoadClassifier.isNoStopStep("TURN_RIGHT", "Kumru Sk. yönünde sağa dönün"));
        assertFalse(RoadClassifier.isNoStopStep("TURN_LEFT", "Yüzbaşı İbrahim Hakkı Cd. yönünde sola dönün"));
    }

    @Test
    void lettersBeforeO_doNotCountAsMotorwayNumber() {
        // "PO-12" ya da "BO-3" gibi bir ad otoyol sayılmamalı
        assertFalse(RoadClassifier.isNoStopStep("STRAIGHT", "PO-12 Sk. yönünde ilerleyin"));
    }
}
