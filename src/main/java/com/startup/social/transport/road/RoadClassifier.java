package com.startup.social.transport.road;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Google rota adımlarından "buraya araç yanaşıp yolcu alabilir mi?" kararını verir.
 *
 * Google yol tipini doğrudan vermiyor; elimizde her adımın manevrası, talimat metni ve uzunluğu var.
 * İzmir rotalarından gerçek örnekler (bkz. RoadClassifierTest):
 * <pre>
 *   "İzmir Çevre Yolu/O-30/E87 girin"                       → otoyol            → YASAK
 *   "Seyrek/Çeşme yönündeki rampaya girin" (RAMP_*)          → rampa             → YASAK
 *   "İzmir-Çanakkale Yolu/D550 girin"                        → şehirlerarası D   → YASAK
 *   "Anadolu Cd./D550 ... " 5.3 km tek parça (= Altınyol)    → hızlı yol         → YASAK
 *   "Anadolu Cd./D550 ... " 1.7 km (Karşıyaka içi)           → ana cadde         → SERBEST
 *   "Ankara Cd. Yanyolu girin"                               → yan yol           → SERBEST (ideal)
 *   "Döner kavşaktan Konak Tüneli yönündeki 1. çıkışa girin" → tünel             → YASAK
 *   "Kumru Sk. yönünde sağa dönün"                           → ara sokak         → son çare
 * </pre>
 * Kural (kullanıcı kararı, 2026-11-30): otoyol, rampa, kavşak içi, köprü/tünel/viyadük/geçit KESİN yasak;
 * otoyol gibi işleyen D-yolları ve hızlı yollarda yalnızca ESHOT durak cebinde durulur; öncelik ESHOT durağı,
 * sonra ana cadde, ara sokak yalnızca yakında ikisi de yoksa (bkz. StopPointSelector).
 * Şüphede kalınca YASAK tarafı seçilir — yanlış yasak yolcuyu biraz yürütür, yanlış izin tehlikelidir.
 */
public final class RoadClassifier {

    enum RoadClass { NO_STOP, BUS_STOP_ONLY, SIDE_STREET, MAIN_STREET }

    private static final Locale TR = Locale.forLanguageTag("tr");

    /** "O-30", "O-5" otoyol numaraları ve otoyol/çevre yolu kelimeleri. */
    private static final Pattern MOTORWAY = Pattern.compile(
            "(^|[^\\p{L}\\d])O-\\d+|otoyol|otoban|çevre ?yolu",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    /** Araç yanaşamayan yapılar ve rampa/çıkış ifadeleri. */
    private static final Pattern STRUCTURE = Pattern.compile(
            "köprü|viyadük|tünel|alt ?geçit|üst ?geçit|rampa|çıkışına girin",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    /** Devlet yolu numarası (D550, D300...). */
    private static final Pattern STATE_ROAD = Pattern.compile("(^|[^\\p{L}\\d])D-?\\d{3}", Pattern.UNICODE_CASE);

    private static final Pattern SERVICE_ROAD = Pattern.compile("yan ?yol", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    /** Şehirlerarası yol adı: "Sivrihisar - Afyon - İzmir Yolu", "İzmir-Çanakkale Yolu". */
    private static final Pattern INTERCITY_NAME = Pattern.compile(
            "\\p{Lu}\\p{L}+ ?- ?\\p{Lu}\\p{L}+[^/]* Yolu", Pattern.UNICODE_CASE);

    /** Şehir içi cadde/bulvar adı. */
    private static final Pattern URBAN_NAME = Pattern.compile(
            "(^|[^\\p{L}])(cd|cad|caddesi|blv|bulvar|bulvarı|meydan|meydanı)([^\\p{L}]|$)",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    /** Ara sokak adı. */
    private static final Pattern SIDE_NAME = Pattern.compile(
            "(^|[^\\p{L}])(sk|sok|sokak|sokağı|çk|çıkmazı)([^\\p{L}]|$)",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    /**
     * Bir D-yolunun cadde adı taşısa bile kesintisiz bu kadar uzun tek adım olması, kavşaksız hızlı yol
     * olduğunu gösterir (Altınyol 5.3 km, Mürselpaşa 4.3 km). Şehir içi gerçek caddeler daha sık bölünür.
     */
    static final double STATE_ROAD_EXPRESSWAY_STEP_METERS = 2_500;

    /** Rampa adımının yalnızca başı rampa; adım uzunsa geri kalanı gittiği caddeye göre sınıflanır. */
    static final double RAMP_ONLY_METERS = 600;

    /** Kavşak (döner kavşak, U dönüşü) çevresi. */
    static final double ROUNDABOUT_METERS = 80;

    /** Her dönüş noktasının (kavşağın) iki yanı: kavşağın ortasında yolcu alınmaz. */
    static final double TURN_POINT_METERS = 30;

    /** Yasak parçaların uçlarına eklenen pay (adım çizgileri ile ana çizgi arasındaki küçük farklar için). */
    static final double EDGE_BUFFER_METERS = 40;

    /** Varsayılan İzmir hızlı yolları (application.properties ile değiştirilebilir). */
    static final List<String> DEFAULT_NO_STOP_ROAD_NAMES = List.of(
            "Altınyol", "Yeşildere", "Mürselpaşa", "Mürsel Paşa");

    private static volatile List<String> noStopRoadNames = normalize(DEFAULT_NO_STOP_ROAD_NAMES);

    private RoadClassifier() {
    }

    /** Uygulama açılışında ayardan gelen hızlı yol adları (boşsa varsayılan liste kalır). */
    static void configureNoStopRoadNames(Collection<String> names) {
        if (names == null || names.stream().allMatch(name -> name == null || name.isBlank())) {
            noStopRoadNames = normalize(DEFAULT_NO_STOP_ROAD_NAMES);
            return;
        }
        noStopRoadNames = normalize(names);
    }

    /** Geriye uyumluluk: uzunluğu bilinmeyen tek adım için "durak konamaz mı?". */
    static boolean isNoStopStep(String maneuver, String instructions) {
        return classify(maneuver, instructions, 0) == RoadClass.NO_STOP;
    }

    static RoadClass classify(String maneuver, String instructions, double lengthMeters) {
        String upperManeuver = maneuver == null ? "" : maneuver.toUpperCase(Locale.ROOT);
        String road = roadText(upperManeuver, instructions);
        String lower = road.toLowerCase(TR);

        if (MOTORWAY.matcher(road).find()) {
            return RoadClass.NO_STOP;
        }
        boolean ramp = upperManeuver.startsWith("RAMP_") || STRUCTURE.matcher(road).find();
        if (ramp && !(lengthMeters > RAMP_ONLY_METERS && isRampOnly(road))) {
            return RoadClass.NO_STOP;
        }
        for (String name : noStopRoadNames) {
            if (lower.contains(name)) {
                return RoadClass.BUS_STOP_ONLY; // Yeşildere gibi hızlı yol: yalnızca durak cebinde
            }
        }
        if (STATE_ROAD.matcher(road).find() && !SERVICE_ROAD.matcher(road).find()) {
            if (!URBAN_NAME.matcher(road).find()) {
                return RoadClass.BUS_STOP_ONLY; // "İzmir-Çanakkale Yolu/D550": şehirlerarası bölünmüş yol
            }
            if (lengthMeters > STATE_ROAD_EXPRESSWAY_STEP_METERS) {
                return RoadClass.BUS_STOP_ONLY; // "Anadolu Cd./D550" 5 km kavşaksız = Altınyol
            }
            if ("MERGE".equals(upperManeuver)) {
                return RoadClass.BUS_STOP_ONLY; // D-yoluna şerit birleşmesiyle girilir = hızlı yol (Altınyol girişi)
            }
            if (INTERCITY_NAME.matcher(road).find()) {
                return RoadClass.BUS_STOP_ONLY; // "Ankara Cd./Sivrihisar - Afyon - İzmir Yolu/D300": ana şeritler
            }
        }
        if (SERVICE_ROAD.matcher(road).find() || URBAN_NAME.matcher(road).find()) {
            return RoadClass.MAIN_STREET;
        }
        return RoadClass.SIDE_STREET; // sokak adı ya da hiç ad yok ("Sağa dönün")
    }

    /**
     * Adımlardan durak aralıklarını çıkarır: önce yasaklar (birleştirilmiş, payla), sonra ara sokaklar.
     * Adımların metreleri rotanın başından itibaren ve rota uzunluğuna ölçeklenmiş olmalı.
     */
    public static List<NoStopRange> ranges(List<RouteStep> steps, double routeLengthMeters) {
        if (steps == null || steps.isEmpty() || routeLengthMeters <= 0) {
            return List.of();
        }
        List<double[]> hard = new ArrayList<>();
        List<double[]> busOnly = new ArrayList<>();
        List<double[]> side = new ArrayList<>();
        for (int index = 0; index < steps.size(); index++) {
            RouteStep step = steps.get(index);
            String maneuver = step.maneuver() == null ? "" : step.maneuver().toUpperCase(Locale.ROOT);
            RoadClass roadClass = classify(step.maneuver(), step.instructions(), step.lengthMeters());

            if (roadClass == RoadClass.NO_STOP) {
                hard.add(new double[]{step.startMeters() - EDGE_BUFFER_METERS, step.endMeters() + EDGE_BUFFER_METERS});
                continue;
            }
            if (roadClass == RoadClass.BUS_STOP_ONLY) {
                busOnly.add(new double[]{step.startMeters() - EDGE_BUFFER_METERS, step.endMeters() + EDGE_BUFFER_METERS});
            }
            // Uzun rampa adımı: rampanın kendisi yasak, devamı caddeye göre
            if (maneuver.startsWith("RAMP_") || STRUCTURE.matcher(nullToEmpty(step.instructions())).find()) {
                hard.add(new double[]{step.startMeters() - EDGE_BUFFER_METERS, step.startMeters() + RAMP_ONLY_METERS});
            }
            if (maneuver.startsWith("ROUNDABOUT_") || maneuver.startsWith("UTURN_")) {
                hard.add(new double[]{step.startMeters() - ROUNDABOUT_METERS, step.startMeters() + ROUNDABOUT_METERS});
            } else if (index > 0) {
                hard.add(new double[]{step.startMeters() - TURN_POINT_METERS, step.startMeters() + TURN_POINT_METERS});
            }
            if (roadClass == RoadClass.SIDE_STREET) {
                side.add(new double[]{step.startMeters(), step.endMeters()});
            }
        }

        List<NoStopRange> result = new ArrayList<>(merge(hard, routeLengthMeters, NoStopRange.Kind.NO_STOP));
        result.addAll(merge(busOnly, routeLengthMeters, NoStopRange.Kind.BUS_STOP_ONLY));
        result.addAll(merge(side, routeLengthMeters, NoStopRange.Kind.SIDE_STREET));
        return result;
    }

    /** Talimattan aracın üzerinde gideceği yolu anlatan kısmı ayıklar. */
    private static String roadText(String upperManeuver, String instructions) {
        String text = nullToEmpty(instructions).replace('\n', ' ');
        int hint = text.indexOf(" / Aradığınız");
        if (hint >= 0) {
            text = text.substring(0, hint);
        }
        // "Anadolu Cd./D550 yönünden 6271. Sk. konumuna doğru ilerleyin": araç Anadolu Cd. üzerinde
        if ("DEPART".equals(upperManeuver)) {
            int from = text.indexOf(" yönünden ");
            if (from > 0) {
                return text.substring(0, from);
            }
            int toward = text.indexOf(" konumuna doğru");
            if (toward > 0) {
                return text.substring(0, toward);
            }
        }
        return text;
    }

    /** "X yönündeki rampaya girin" gibi adımda, rampanın gittiği yer şehir içi bir cadde mi? */
    private static boolean isRampOnly(String road) {
        return URBAN_NAME.matcher(road).find() && !MOTORWAY.matcher(road).find()
                && !road.toLowerCase(TR).matches(".*(köprü|viyadük|tünel|geçit).*");
    }

    private static List<NoStopRange> merge(List<double[]> ranges, double routeLengthMeters, NoStopRange.Kind kind) {
        List<double[]> sorted = new ArrayList<>(ranges);
        sorted.sort(Comparator.comparingDouble(range -> range[0]));
        List<NoStopRange> merged = new ArrayList<>();
        for (double[] range : sorted) {
            double start = Math.max(0, range[0]);
            double end = Math.min(routeLengthMeters, range[1]);
            if (end <= start) {
                continue;
            }
            NoStopRange last = merged.isEmpty() ? null : merged.getLast();
            if (last != null && start <= last.endMeters()) {
                merged.set(merged.size() - 1, new NoStopRange(last.startMeters(), Math.max(last.endMeters(), end), kind));
            } else {
                merged.add(new NoStopRange(start, end, kind));
            }
        }
        return merged;
    }

    private static List<String> normalize(Collection<String> names) {
        return names.stream()
                .filter(name -> name != null && !name.isBlank())
                .map(name -> name.trim().toLowerCase(TR))
                .toList();
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
