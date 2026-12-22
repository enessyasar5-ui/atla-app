package com.startup.social.transport.road;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Arrays;

/**
 * Şehre özgü hızlı yol adlarını ayardan RoadClassifier'a verir. Bu yollarda yalnızca ESHOT durak cebinde
 * yolcu alınır. Örnek: app.transport.bus-stop-only-roads=Altınyol,Yeşildere,Mürselpaşa
 */
@Component
public class RoadClassifierSettings {

    public RoadClassifierSettings(@Value("${app.transport.bus-stop-only-roads:}") String names) {
        RoadClassifier.configureNoStopRoadNames(Arrays.asList(names.split(",")));
    }
}
