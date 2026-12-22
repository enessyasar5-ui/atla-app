package com.startup.social.transport.road;

import java.util.List;

/**
 * "Araç burada durup yolcu alabilir mi?" sorusunun tek cevabı.
 *
 * <p>Değişmez kural: şüphede "durma". Yanlış "hayır" yolcuyu biraz yürütür, yanlış "evet" tehlikelidir.
 * Kuralların kendisi testlerdedir: RoadRulesTest, RoadRulesIzmirTest ve 25 gerçek rota ile RoadRulesFieldTest.
 */
public interface RoadRules {

    RoadClass classify(RouteStep step);

    /**
     * Rotanın serbest olmayan parçaları (yasaklar, yalnızca durak, ara sokak).
     * Adımların metreleri rotanın başından itibaren olmalıdır.
     */
    List<NoStopRange> ranges(List<RouteStep> steps, double routeLengthMeters);
}
