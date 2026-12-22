package com.startup.social;

import com.startup.social.repository.DriverPointTransactionRepository;
import com.startup.social.repository.DriverProfileRepository;
import com.startup.social.repository.EventRepository;
import com.startup.social.repository.PassengerIntentRepository;
import com.startup.social.repository.PaymentTransactionRepository;
import com.startup.social.repository.ReservationRepository;
import com.startup.social.repository.RideRequestRepository;
import com.startup.social.repository.RouteOfferRepository;
import com.startup.social.repository.StopSuggestionRepository;
import com.startup.social.repository.SubscriptionPlanRepository;
import com.startup.social.repository.SubscriptionRepository;
import com.startup.social.repository.SubscriptionTransactionRepository;
import com.startup.social.repository.TripSessionRepository;
import com.startup.social.repository.UserRepository;
import com.startup.social.repository.VehicleProfileRepository;
import com.startup.social.repository.VenueRepository;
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
                .layer("live").definedBy(TRANSPORT + "live")
                .layer("request").definedBy(TRANSPORT + "request")
                .layer("match").definedBy(TRANSPORT + "match")
                .layer("trip").definedBy(TRANSPORT + "trip")
                .layer("offer").definedBy(TRANSPORT + "offer")
                .layer("stop").definedBy(TRANSPORT + "stop")
                .layer("objection").definedBy(TRANSPORT + "objection")
                .layer("waiting").definedBy(TRANSPORT + "waiting")
                .layer("pairing").definedBy(TRANSPORT + "pairing")
                .whereLayer("live").mayNotBeAccessedByAnyLayer()
                .whereLayer("request").mayOnlyBeAccessedByLayers("live")
                .whereLayer("match").mayOnlyBeAccessedByLayers("request")
                .whereLayer("trip").mayOnlyBeAccessedByLayers("match", "request", "live")
                .whereLayer("offer").mayOnlyBeAccessedByLayers("trip", "match", "request", "live")
                .whereLayer("stop").mayOnlyBeAccessedByLayers("offer", "match", "request")
                .whereLayer("objection").mayOnlyBeAccessedByLayers("match")
                .whereLayer("waiting").mayOnlyBeAccessedByLayers("offer", "trip", "match", "request")
                .whereLayer("pairing").mayOnlyBeAccessedByLayers("waiting", "offer", "match", "request")
                .check(APP);
    }

    @Test
    void theInsideOfAModuleIsNotVisibleOutside() {
        classes().that().resideInAnyPackage(TRANSPORT + "request", TRANSPORT + "match", TRANSPORT + "trip",
                        TRANSPORT + "offer", TRANSPORT + "stop", TRANSPORT + "objection", "com.startup.social.company",
                        "com.startup.social.event", "com.startup.social.payment", "com.startup.social.subscription",
                        "com.startup.social.notice", "com.startup.social.audit", "com.startup.social.driver",
                        "com.startup.social.account", "com.startup.social.profile", "com.startup.social.privacy",
                        TRANSPORT + "waiting", TRANSPORT + "pairing", TRANSPORT + "live")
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
        owner(RideRequestRepository.class, "request", Set.of("RatingService",
                "SafetyService", "TopicSubscriptionGuard"));
        owner(TripSessionRepository.class, "trip", Set.of("SafetyService",
                "TopicSubscriptionGuard", "WaitingService"));
        owner(VirtualStopRepository.class, "stop", Set.of());
        owner(StopSuggestionRepository.class, "stop", Set.of());
    }

    @Test
    void eachEventAndPaymentTableHasOneOwner() {
        ownerIn("com.startup.social.event", EventRepository.class, Set.of());
        ownerIn("com.startup.social.event", VenueRepository.class, Set.of());
        ownerIn("com.startup.social.event", ReservationRepository.class, Set.of());
        ownerIn("com.startup.social.event", PaymentTransactionRepository.class, Set.of());
        ownerIn("com.startup.social.subscription", SubscriptionRepository.class, Set.of());
        ownerIn("com.startup.social.subscription", SubscriptionPlanRepository.class, Set.of());
        ownerIn("com.startup.social.subscription", SubscriptionTransactionRepository.class, Set.of());
    }

    /** Hesap en alttadır: herkes ona bakar, o kimseye bakmaz. */
    @Test
    void accountsKnowNothingAboutOtherModules() {
        ownerIn("com.startup.social.account", UserRepository.class, Set.of("ReferralService", "CustomUserDetailsService"));
        noClasses().that().resideInAPackage("com.startup.social.account")
                .should().dependOnClassesThat().resideInAnyPackage("com.startup.social.transport..", "com.startup.social.feature..",
                        "com.startup.social.company", "com.startup.social.driver", "com.startup.social.event", "com.startup.social.payment",
                        "com.startup.social.subscription", "com.startup.social.notice", "com.startup.social.audit",
                        "com.startup.social.profile", "com.startup.social.privacy")
                .check(APP);
    }

    @Test
    void eachDriverTableHasOneOwner() {
        ownerIn("com.startup.social.driver", DriverProfileRepository.class, Set.of());
        ownerIn("com.startup.social.driver", VehicleProfileRepository.class, Set.of());
        ownerIn("com.startup.social.driver", DriverPointTransactionRepository.class, Set.of());
        owner(PassengerIntentRepository.class, "waiting", Set.of());
    }

    /** Ödeme, neyin parasını taşıdığını bilmez: yeni ücretli özellik eklemek ödeme koduna dokunmaz. */
    @Test
    void paymentKnowsNothingAboutWhatIsPaidFor() {
        noClasses().that().resideInAPackage("com.startup.social.payment")
                .should().dependOnClassesThat().resideInAnyPackage("com.startup.social.event", "com.startup.social.subscription",
                        "com.startup.social.transport..")
                .check(APP);
    }

    @Test
    void theAppNeverUsesDemoData() {
        noClasses().that().resideOutsideOfPackage("com.startup.social.demo..")
                .should().dependOnClassesThat().resideInAPackage("com.startup.social.demo..")
                .check(APP);
    }

    /** Bölmeden önce de tabloyu doğrudan okuyan sınıflar. Liste yalnızca kısalabilir, yeni ad eklenmez. */
    private static void owner(Class<?> repository, String module, Set<String> olderReaders) {
        ownerIn(TRANSPORT + module, repository, olderReaders);
    }

    private static void ownerIn(String module, Class<?> repository, Set<String> olderReaders) {
        noClasses().that().resideOutsideOfPackages(module, "com.startup.social.demo", "com.startup.social.repository")
                .and(DescribedPredicate.describe("are not older readers",
                        (JavaClass type) -> !olderReaders.contains(type.getSimpleName())))
                .should().dependOnClassesThat().areAssignableTo(repository)
                .because("the " + module + " module owns this table")
                .check(APP);
    }
}
