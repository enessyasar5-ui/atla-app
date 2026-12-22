package com.startup.social.transport.road;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Google yol tipini söylemez, yalnızca Türkçe talimat verir ("Anadolu Cd./D550 yönünde sola dönün").
 * Bu sınıf yolun türünü o metinden, manevradan ve adımın uzunluğundan çıkarır.
 */
@Component
class TurkishRoadRules implements RoadRules {

    private static final Locale TR = Locale.forLanguageTag("tr");

    /** Cadde adı taşıyan bir devlet yolu bu kadar uzun süre kesilmiyorsa hızlı yol olabilir (Altınyol 5,3 km). */
    private static final double FAST_ROAD_STEP_METERS = 2_500;
    /** Rampadan sonra caddeye çıkan uzun adımda yalnızca bu kadarı rampadır. */
    private static final double RAMP_METERS = 600;
    private static final double AROUND_ROUNDABOUT_METERS = 80;
    private static final double AROUND_TURN_METERS = 30;
    /** Adım çizgisi ile yol çizgisi tam örtüşmez; yasaklar iki uçtan bu kadar taşar. */
    private static final double SAFETY_MARGIN_METERS = 40;

    // Küçük harfe çevrilmiş metinde aranır
    private static final Pattern MOTORWAY = Pattern.compile("(?<![\\p{L}\\d])o-\\d|otoyol|otoban|çevre ?yolu");
    private static final Pattern BRIDGE_OR_TUNNEL = Pattern.compile("köprü|viyadük|tünel|geçit");
    private static final Pattern RAMP = Pattern.compile("rampa|çıkışına girin");
    private static final Pattern STATE_ROAD = Pattern.compile("(?<![\\p{L}\\d])d-?\\d{3}");
    private static final Pattern SERVICE_ROAD = Pattern.compile("yan ?yol");
    private static final Pattern CITY_STREET = word("cd|cad|caddesi|blv|bulvar|bulvarı|meydan|meydanı");
    private static final Pattern SIDE_STREET = word("sk|sok|sokak|sokağı|çk|çıkmazı");
    // Büyük harfe bakar: "İzmir-Çanakkale Yolu"
    private static final Pattern INTERCITY_ROAD = Pattern.compile("\\p{Lu}\\p{L}+ ?- ?\\p{Lu}\\p{L}+[^/]* Yolu");

    private final List<String> fastRoads;

    TurkishRoadRules(@Value("${app.transport.bus-stop-only-roads:}") String fastRoads) {
        String names = fastRoads == null || fastRoads.isBlank() ? "Yeşildere,Mürselpaşa,Mürsel Paşa" : fastRoads;
        this.fastRoads = Arrays.stream(names.split(","))
                .map(name -> name.trim().toLowerCase(TR))
                .filter(name -> !name.isEmpty())
                .toList();
    }

    @Override
    public RoadClass classify(RouteStep step) {
        String maneuver = maneuver(step);
        String road = roadUnderTheCar(maneuver, text(step));
        String name = road.toLowerCase(TR);

        if (has(MOTORWAY, name) || has(BRIDGE_OR_TUNNEL, name)) {
            return RoadClass.NO_STOP;
        }
        if (isRamp(maneuver, name) && !(step.lengthMeters() > RAMP_METERS && has(CITY_STREET, name))) {
            return RoadClass.NO_STOP;
        }
        if (fastRoads.stream().anyMatch(name::contains)) {
            return RoadClass.BUS_STOP_ONLY;
        }
        if (has(STATE_ROAD, name) && !has(SERVICE_ROAD, name)) {
            if (!has(CITY_STREET, name) || has(INTERCITY_ROAD, road)) {
                return RoadClass.BUS_STOP_ONLY; // "İzmir-Çanakkale Yolu/D550"
            }
            if (step.lengthMeters() > FAST_ROAD_STEP_METERS || maneuver.equals("MERGE")) {
                return RoadClass.DOUBTFUL; // Google, Altınyol'a da "Anadolu Cd./D550" der: bir kısmı hızlı, bir kısmı cadde
            }
        }
        if (name.contains("altınyol")) {
            return RoadClass.DOUBTFUL;
        }
        if (has(SERVICE_ROAD, name) || has(CITY_STREET, name)) {
            return RoadClass.MAIN_STREET;
        }
        if (has(SIDE_STREET, name)) {
            return RoadClass.SIDE_STREET;
        }
        return RoadClass.DOUBTFUL; // "Sağa dönün": hangi yol olduğunu bilmiyoruz
    }

    @Override
    public List<NoStopRange> ranges(List<RouteStep> steps, double routeLengthMeters) {
        if (steps == null || steps.isEmpty() || routeLengthMeters <= 0) {
            return List.of();
        }
        List<NoStopRange> found = new ArrayList<>();
        for (RouteStep step : steps) {
            double start = step.startMeters();
            double end = step.endMeters();
            RoadClass roadClass = classify(step);
            switch (roadClass) {
                case NO_STOP -> add(found, start - SAFETY_MARGIN_METERS, end + SAFETY_MARGIN_METERS, NoStopRange.Kind.NO_STOP);
                case BUS_STOP_ONLY -> add(found, start - SAFETY_MARGIN_METERS, end + SAFETY_MARGIN_METERS, NoStopRange.Kind.BUS_STOP_ONLY);
                case DOUBTFUL -> add(found, start - SAFETY_MARGIN_METERS, end + SAFETY_MARGIN_METERS, NoStopRange.Kind.DOUBTFUL);
                case SIDE_STREET -> add(found, start, end, NoStopRange.Kind.SIDE_STREET);
                case MAIN_STREET -> { }
            }
            if (roadClass != RoadClass.NO_STOP) {
                blockTheBeginning(found, step, step == steps.getFirst());
            }
        }
        List<NoStopRange> result = new ArrayList<>();
        for (NoStopRange.Kind kind : NoStopRange.Kind.values()) {
            result.addAll(join(found, kind, routeLengthMeters));
        }
        return result;
    }

    /** Adım bir kavşakla ya da rampayla başlar: durulabilen bir yolda bile o nokta yasaktır. */
    private static void blockTheBeginning(List<NoStopRange> found, RouteStep step, boolean first) {
        double start = step.startMeters();
        String maneuver = maneuver(step);
        String name = text(step).toLowerCase(TR);
        if (isRamp(maneuver, name) || has(BRIDGE_OR_TUNNEL, name)) {
            add(found, start - SAFETY_MARGIN_METERS, start + RAMP_METERS, NoStopRange.Kind.NO_STOP);
        }
        if (maneuver.startsWith("ROUNDABOUT_") || maneuver.startsWith("UTURN_")) {
            add(found, start - AROUND_ROUNDABOUT_METERS, start + AROUND_ROUNDABOUT_METERS, NoStopRange.Kind.NO_STOP);
        } else if (!first) {
            add(found, start - AROUND_TURN_METERS, start + AROUND_TURN_METERS, NoStopRange.Kind.NO_STOP);
        }
    }

    private static void add(List<NoStopRange> ranges, double from, double to, NoStopRange.Kind kind) {
        ranges.add(new NoStopRange(from, to, kind));
    }

    /** Aynı türden, üst üste binen parçaları birleştirir ve rotanın içinde tutar. */
    private static List<NoStopRange> join(List<NoStopRange> ranges, NoStopRange.Kind kind, double routeLengthMeters) {
        List<NoStopRange> joined = new ArrayList<>();
        ranges.stream()
                .filter(range -> range.kind() == kind)
                .map(range -> new NoStopRange(Math.max(0, range.startMeters()), Math.min(routeLengthMeters, range.endMeters()), kind))
                .filter(range -> range.endMeters() > range.startMeters())
                .sorted(Comparator.comparingDouble(NoStopRange::startMeters))
                .forEach(range -> {
                    NoStopRange last = joined.isEmpty() ? null : joined.getLast();
                    if (last == null || range.startMeters() > last.endMeters()) {
                        joined.add(range);
                    } else {
                        joined.set(joined.size() - 1,
                                new NoStopRange(last.startMeters(), Math.max(last.endMeters(), range.endMeters()), kind));
                    }
                });
        return joined;
    }

    /** Talimatın, aracın üzerinde gittiği yolu anlatan kısmı (sonraki dönüşün ve ipuçlarının adı karışmasın). */
    private static String roadUnderTheCar(String maneuver, String text) {
        String road = before(text, " / Aradığınız");
        if (maneuver.equals("DEPART")) { // "Anadolu Cd. yönünden 6271. Sk. konumuna doğru": araç Anadolu Cd. üzerinde
            String from = before(road, " yönünden ");
            return from.equals(road) ? before(road, " konumuna doğru") : from;
        }
        return road;
    }

    private static String before(String text, String marker) {
        int index = text.indexOf(marker);
        return index > 0 ? text.substring(0, index) : text;
    }

    private static boolean isRamp(String maneuver, String name) {
        return maneuver.startsWith("RAMP_") || has(RAMP, name);
    }

    private static String maneuver(RouteStep step) {
        return step.maneuver() == null ? "" : step.maneuver().toUpperCase(Locale.ROOT);
    }

    private static String text(RouteStep step) {
        return step.instructions() == null ? "" : step.instructions().replace('\n', ' ');
    }

    private static boolean has(Pattern pattern, String text) {
        return pattern.matcher(text).find();
    }

    private static Pattern word(String alternatives) {
        return Pattern.compile("(?<!\\p{L})(" + alternatives + ")(?!\\p{L})");
    }
}
