package com.startup.social;

import com.startup.social.repository.RideRequestRepository;
import com.startup.social.repository.RouteOfferRepository;
import com.startup.social.repository.StopSuggestionRepository;
import com.startup.social.repository.TripSessionRepository;
import com.startup.social.repository.VirtualStopRepository;
import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.Architectures.layeredArchitecture;

/**
 * Modül sınırları (docs/decisions/001 ve 002). Bir modülün silinip yeniden yazılabilmesi, başkalarının onun içini
 * değil yalnızca arayüzünü kullanmasına bağlıdır. Bu test kırılırsa çözüm kuralı gevşetmek değil, arayüze eklemektir.
 */
class ModuleBoundaryTest {

    private static final JavaClasses APP = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("com.startup.social");

    private static final String TRANSPORT = "com.startup.social.transport.";

    @Test
    void transportModulesDependInOneDirection() {
        layeredArchitecture().consideringOnlyDependenciesInAnyPackage("com.startup.social.transport..")
                .layer("request").definedBy(TRANSPORT + "request")
                .layer("match").definedBy(TRANSPORT + "match")
                .layer("trip").definedBy(TRANSPORT + "trip")
                .layer("offer").definedBy(TRANSPORT + "offer")
                .layer("stop").definedBy(TRANSPORT + "stop")
                .layer("objection").definedBy(TRANSPORT + "objection")
                .whereLayer("request").mayNotBeAccessedByAnyLayer()
                .whereLayer("match").mayOnlyBeAccessedByLayers("request")
                .whereLayer("trip").mayOnlyBeAccessedByLayers("match", "request")
                .whereLayer("offer").mayOnlyBeAccessedByLayers("trip", "match", "request")
                .whereLayer("stop").mayOnlyBeAccessedByLayers("offer", "match", "request")
                .whereLayer("objection").mayOnlyBeAccessedByLayers("match")
                .check(APP);
    }

    @Test
    void theInsideOfAModuleIsNotVisibleOutside() {
        classes().that().resideInAnyPackage(TRANSPORT + "request", TRANSPORT + "match", TRANSPORT + "trip",
                        TRANSPORT + "offer", TRANSPORT + "stop", TRANSPORT + "objection", "com.startup.social.company")
                .and().areNotInterfaces().and().areNotRecords().and().areTopLevelClasses()
                .should().bePackagePrivate()
                .check(APP);
    }

    @Test
    void roadRulesKnowNothingAboutRides() {
        noClasses().that().resideInAnyPackage(TRANSPORT + "road", TRANSPORT + "shared")
                .should().dependOnClassesThat().resideInAnyPackage(TRANSPORT + "request", TRANSPORT + "match",
                        TRANSPORT + "trip", TRANSPORT + "offer", TRANSPORT + "stop")
                .check(APP);
    }

    @Test
    void eachTransportTableHasOneOwner() {
        owner(RouteOfferRepository.class, "offer", Set.of());
        owner(RideRequestRepository.class, "request", Set.of("PrivacyService", "ApproachNotifier", "RatingService",
                "SafetyService", "TopicSubscriptionGuard"));
        owner(TripSessionRepository.class, "trip", Set.of("TripLocationController", "ApproachNotifier", "SafetyService",
                "TopicSubscriptionGuard", "PassengerIntentService"));
        owner(VirtualStopRepository.class, "stop", Set.of());
        owner(StopSuggestionRepository.class, "stop", Set.of());
    }

    @Test
    void theAppNeverUsesDemoData() {
        noClasses().that().resideOutsideOfPackage("com.startup.social.demo..")
                .should().dependOnClassesThat().resideInAPackage("com.startup.social.demo..")
                .check(APP);
    }

    /** Bölmeden önce de tabloyu doğrudan okuyan sınıflar. Liste yalnızca kısalabilir, yeni ad eklenmez. */
    private static void owner(Class<?> repository, String module, Set<String> olderReaders) {
        noClasses().that().resideOutsideOfPackages(TRANSPORT + module, "com.startup.social.demo", "com.startup.social.repository")
                .and(DescribedPredicate.describe("are not older readers",
                        (JavaClass type) -> !olderReaders.contains(type.getSimpleName())))
                .should().dependOnClassesThat().areAssignableTo(repository)
                .because("the " + module + " module owns this table")
                .check(APP);
    }
}
