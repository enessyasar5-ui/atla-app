package com.startup.social;

import com.startup.social.entity.Company;
import com.startup.social.entity.CompanyMembership;
import com.startup.social.entity.ContextType;
import com.startup.social.entity.DriverApplicationStatus;
import com.startup.social.entity.DriverProfile;
import com.startup.social.entity.Event;
import com.startup.social.entity.EventPackage;
import com.startup.social.entity.EventPaymentMode;
import com.startup.social.entity.EventStage;
import com.startup.social.entity.EventType;
import com.startup.social.entity.EventVisibility;
import com.startup.social.entity.RideRequest;
import com.startup.social.entity.RideRequestStatus;
import com.startup.social.entity.RouteOffer;
import com.startup.social.entity.StopType;
import com.startup.social.entity.Subscription;
import com.startup.social.entity.SubscriptionPlan;
import com.startup.social.entity.TripSession;
import com.startup.social.entity.TripSessionStatus;
import com.startup.social.entity.User;
import com.startup.social.entity.VehicleProfile;
import com.startup.social.entity.Venue;
import com.startup.social.entity.VirtualStop;
import com.startup.social.repository.CompanyMembershipRepository;
import com.startup.social.repository.CompanyRepository;
import com.startup.social.repository.DriverPointTransactionRepository;
import com.startup.social.repository.DriverProfileRepository;
import com.startup.social.repository.EventRepository;
import com.startup.social.repository.RideRequestRepository;
import com.startup.social.repository.RouteOfferRepository;
import com.startup.social.repository.StopSuggestionRepository;
import com.startup.social.repository.SubscriptionPlanRepository;
import com.startup.social.repository.SubscriptionRepository;
import com.startup.social.repository.TripSessionRepository;
import com.startup.social.repository.UserRepository;
import com.startup.social.repository.VehicleProfileRepository;
import com.startup.social.repository.VenueRepository;
import com.startup.social.repository.VirtualStopRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@SpringBootApplication
public class SocialApplication {

    private static final Set<String> LEGACY_SEEDED_ROUTE_NOTES = Set.of(
            "Open network ride for subscribers",
            "Company shuttle style shared ride",
            "Sabah Bornova yonune giden paylasimli rota",
            "Ege Universitesi tarafina sabah cikisi",
            "Menemen - Cigli - Bornova sabah hatti",
            "Cigli Itfaiye ve Canakkale Asfalti uzerinden Bornova kampus servisi",
            "Cigli cevresinden toplayip Bornova kampuse ilerleyen yakin rota"
    );
    private static final Set<String> LEGACY_SCENARIO_PASSENGER_EMAILS = Set.of(
            "yolcu.cigli@ornek-sirket.example",
            "yolcu.ayyildiz@ornek-sirket.example",
            "yolcu.alaybey@ornek-sirket.example"
    );
    private static final Set<String> TRANSPORT_DEMO_USER_EMAILS = Set.of(
            "driver@ornek-sirket.example",
            "driver800@ornek-sirket.example",
            "yolcu.cigli@ornek-sirket.example",
            "yolcu.ayyildiz@ornek-sirket.example",
            "yolcu.alaybey@ornek-sirket.example",
            "yolcu.bayrakli@ornek-sirket.example",
            "yolcu.koprualti@ornek-sirket.example",
            "yolcu.anadolu@ornek-sirket.example",
            "yolcu.bornova@ornek-sirket.example"
    );
    private static final String ROUTE_800_PATH_JSON = """
            [
              {"latitude":38.607600,"longitude":27.070300},
              {"latitude":38.599100,"longitude":27.077500},
              {"latitude":38.544700,"longitude":27.070800},
              {"latitude":38.512400,"longitude":27.067900},
              {"latitude":38.493200,"longitude":27.057800},
              {"latitude":38.496200,"longitude":27.074200},
              {"latitude":38.490200,"longitude":27.083100},
              {"latitude":38.484700,"longitude":27.102600},
              {"latitude":38.484100,"longitude":27.112800},
              {"latitude":38.480800,"longitude":27.137200},
              {"latitude":38.464172,"longitude":27.162386},
              {"latitude":38.476600,"longitude":27.176800},
              {"latitude":38.471400,"longitude":27.216700},
              {"latitude":38.449085,"longitude":27.204824}
            ]
            """;

    public static void main(String[] args) {
        SpringApplication.run(SocialApplication.class, args);
    }

    @Bean
    CommandLineRunner seedData(CompanyRepository companyRepository,
                               CompanyMembershipRepository companyMembershipRepository,
                               VenueRepository venueRepository,
                               EventRepository eventRepository,
                               UserRepository userRepository,
                               DriverProfileRepository driverProfileRepository,
                               VehicleProfileRepository vehicleProfileRepository,
                               VirtualStopRepository virtualStopRepository,
                               RouteOfferRepository routeOfferRepository,
                               RideRequestRepository rideRequestRepository,
                               TripSessionRepository tripSessionRepository,
                               StopSuggestionRepository stopSuggestionRepository,
                               DriverPointTransactionRepository driverPointTransactionRepository,
                               SubscriptionPlanRepository subscriptionPlanRepository,
                               SubscriptionRepository subscriptionRepository,
                               PasswordEncoder passwordEncoder,
                               @Value("${app.seed.transport-demo.enabled:false}") boolean transportDemoSeedEnabled,
                               @Value("${app.seed.demo-data.enabled:false}") boolean demoDataSeedEnabled,
                               PlatformTransactionManager transactionManager) {
        // Tum seed tek transaction'da calisir; aksi halde (open-in-view=false) Event.packages gibi
        // lazy iliskiler bos DB'de ilk acilista LazyInitializationException ile uygulamayi durdurur.
        return args -> new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            Company company = companyRepository.findByCode("ORNEKSIRKET").orElseGet(() -> {
                Company newCompany = new Company();
                newCompany.setName("Ornek Sirket");
                newCompany.setCode("ORNEKSIRKET");
                newCompany.setDescription("Employee social and transport ecosystem");
                return companyRepository.save(newCompany);
            });

            Venue venue = venueRepository.count() > 0
                    ? venueRepository.findAll().get(0)
                    : venueRepository.save(createVenue());

            SubscriptionPlan weeklyPlan = subscriptionPlanRepository.findByName("Haftalik Ulasim")
                    .orElseGet(() -> createPlan(subscriptionPlanRepository, "Haftalik Ulasim", "WEEKLY", "149.99"));
            subscriptionPlanRepository.findByName("Aylik Ulasim")
                    .orElseGet(() -> createPlan(subscriptionPlanRepository, "Aylik Ulasim", "MONTHLY", "499.99"));

            // GUVENLIK: bilinen parolali (123456) demo hesaplar ve demo katalog YALNIZCA acikca izin verilince
            // olusturulur (APP_SEED_DEMO_DATA_ENABLED=true; yerel gelistirme/test). Yayinda varsayilan kapali.
            if (!demoDataSeedEnabled) {
                return;
            }

            User demoUser = userRepository.findByEmail("demo@ornek-sirket.example")
                    .orElseGet(() -> userRepository.save(createUser(
                            "Demo Calisan",
                            "demo@ornek-sirket.example",
                            "05550000001",
                            passwordEncoder.encode("123456")
                    )));

            ensureMembership(companyMembershipRepository, demoUser, company, "Urun", "Uzman");
            ensureEvents(eventRepository, venue, company);
            ensureIndividualCatalog(eventRepository, venue);
            ensureCompanyCatalog(eventRepository, venue, company);
            ensureStops(virtualStopRepository, company, eventRepository);
            ensureActiveSubscription(subscriptionRepository, demoUser, weeklyPlan);

            if (!transportDemoSeedEnabled) {
                return;
            }

            cleanupTransportDemoData(
                    userRepository,
                    companyMembershipRepository,
                    driverProfileRepository,
                    subscriptionRepository,
                    stopSuggestionRepository,
                    routeOfferRepository,
                    rideRequestRepository,
                    tripSessionRepository,
                    driverPointTransactionRepository,
                    virtualStopRepository
            );

            User driverUser = userRepository.findByEmail("driver@ornek-sirket.example")
                    .orElseGet(() -> userRepository.save(createUser(
                            "Demo Surucu",
                            "driver@ornek-sirket.example",
                            "05550000002",
                            passwordEncoder.encode("123456")
                    )));

            User route800Driver = userRepository.findByEmail("driver800@ornek-sirket.example")
                    .orElseGet(() -> userRepository.save(createUser(
                            "800 Hat Surucusu",
                            "driver800@ornek-sirket.example",
                            "05550000080",
                            passwordEncoder.encode("123456")
                    )));

            User koprualtiPassenger = userRepository.findByEmail("yolcu.koprualti@ornek-sirket.example")
                    .orElseGet(() -> userRepository.save(createUser(
                            "Koprualti Test Yolcusu",
                            "yolcu.koprualti@ornek-sirket.example",
                            "05550000081",
                            passwordEncoder.encode("123456")
                    )));

            User anadoluPassenger = userRepository.findByEmail("yolcu.anadolu@ornek-sirket.example")
                    .orElseGet(() -> userRepository.save(createUser(
                            "Anadolu Test Yolcusu",
                            "yolcu.anadolu@ornek-sirket.example",
                            "05550000082",
                            passwordEncoder.encode("123456")
                    )));

            User bornovaPassenger = userRepository.findByEmail("yolcu.bornova@ornek-sirket.example")
                    .orElseGet(() -> userRepository.save(createUser(
                            "Bornova Test Yolcusu",
                            "yolcu.bornova@ornek-sirket.example",
                            "05550000083",
                            passwordEncoder.encode("123456")
                    )));

            User bayrakliPassenger = userRepository.findByEmail("yolcu.bayrakli@ornek-sirket.example")
                    .orElseGet(() -> userRepository.save(createUser(
                            "Bayrakli Test Yolcusu",
                            "yolcu.bayrakli@ornek-sirket.example",
                            "05550000084",
                            passwordEncoder.encode("123456")
                    )));

            ensureMembership(companyMembershipRepository, driverUser, company, "Operasyon", "Surucu");
            ensureDriver(driverProfileRepository, vehicleProfileRepository, driverUser,
                    "34DRIVER2026", "35ORN001", 3, true, 8, 64);
            ensureDriver(driverProfileRepository, vehicleProfileRepository, route800Driver,
                    "35ESHOT800", "35ORN800", 4, false, 12, 120);
            ensureDriverCommuteLocations(
                    driverProfileRepository,
                    route800Driver,
                    "Menemen Gar",
                    38.6076,
                    27.0703,
                    "Turkcell Merkez",
                    38.449085235596,
                    27.204824447632
            );
            resetTransportScenarioData(
                    userRepository,
                    rideRequestRepository,
                    driverPointTransactionRepository,
                    virtualStopRepository,
                    route800Driver
            );
            ensureActiveSubscription(subscriptionRepository, driverUser, weeklyPlan);
            ensureActiveSubscription(subscriptionRepository, route800Driver, weeklyPlan);
            ensureActiveSubscription(subscriptionRepository, koprualtiPassenger, weeklyPlan);
            ensureActiveSubscription(subscriptionRepository, anadoluPassenger, weeklyPlan);
            ensureActiveSubscription(subscriptionRepository, bornovaPassenger, weeklyPlan);
            ensureActiveSubscription(subscriptionRepository, bayrakliPassenger, weeklyPlan);
            ensureTransportScenarioRoute(
                    routeOfferRepository,
                    rideRequestRepository,
                    tripSessionRepository,
                    virtualStopRepository,
                    route800Driver,
                    bayrakliPassenger
            );
        });
    }

    private static Venue createVenue() {
        Venue venue = new Venue();
        venue.setName("Konferans Salonu");
        venue.setAddress("Maslak, Istanbul");
        venue.setContactEmail("hello@afteroffice.house");
        venue.setAcceptsDriverPoints(true);
        return venue;
    }

    private static SubscriptionPlan createPlan(SubscriptionPlanRepository repository,
                                               String name,
                                               String intervalType,
                                               String price) {
        SubscriptionPlan plan = new SubscriptionPlan();
        plan.setName(name);
        plan.setIntervalType(intervalType);
        plan.setPrice(new BigDecimal(price));
        plan.setActive(true);
        return repository.save(plan);
    }

    private static User createUser(String fullName, String email, String phone, String encodedPassword) {
        User user = new User();
        user.setFullName(fullName);
        user.setEmail(email);
        user.setPhone(phone);
        user.setPassword(encodedPassword);
        user.setRole("USER");
        user.setActiveContext(ContextType.INDIVIDUAL);
        return user;
    }

    private static void ensureMembership(CompanyMembershipRepository repository,
                                         User user,
                                         Company company,
                                         String department,
                                         String title) {
        if (repository.findFirstByUserIdAndActiveTrue(user.getId()).isPresent()) {
            return;
        }

        CompanyMembership membership = new CompanyMembership();
        membership.setUser(user);
        membership.setCompany(company);
        membership.setDepartment(department);
        membership.setEmployeeTitle(title);
        membership.setActive(true);
        repository.save(membership);
    }

    private static void ensureDriver(DriverProfileRepository driverProfileRepository,
                                      VehicleProfileRepository vehicleProfileRepository,
                                      User driverUser,
                                      String licenseNumber,
                                      String plateNumber,
                                      int seatCount,
                                      boolean managedByCompany,
                                      int rewardPointsPerPassenger,
                                      int rewardPointBalance) {
        if (driverProfileRepository.findByUserId(driverUser.getId()).isPresent()) {
            return;
        }

        DriverProfile driverProfile = new DriverProfile();
        driverProfile.setUser(driverUser);
        driverProfile.setLicenseNumber(licenseNumber);
        driverProfile.setCompanyOnly(false);
        driverProfile.setManagedByCompany(managedByCompany);
        driverProfile.setRewardProgramEnabled(true);
        driverProfile.setRewardPointsPerPassenger(rewardPointsPerPassenger);
        driverProfile.setRewardPointBalance(rewardPointBalance);
        driverProfile.setTotalRewardPointsEarned(rewardPointBalance);
        driverProfile.setTotalRewardPointsSpent(0);
        driverProfile.setPointValueInTry(1);
        driverProfile.setStatus(DriverApplicationStatus.APPROVED);
        driverProfile.setApprovalNotes("Seeded approved driver");
        driverProfile.setUpdatedAt(LocalDateTime.now());
        DriverProfile savedProfile = driverProfileRepository.save(driverProfile);

        VehicleProfile vehicleProfile = new VehicleProfile();
        vehicleProfile.setDriverProfile(savedProfile);
        vehicleProfile.setPlateNumber(plateNumber);
        vehicleProfile.setSeatCount(seatCount);
        vehicleProfile.setVehicleType("Sedan");
        vehicleProfile.setBrandModel("Toyota Corolla");
        vehicleProfile.setColor("Beyaz");
        vehicleProfile.setInsurancePolicyNumber("POLICY-2026-001");
        vehicleProfileRepository.save(vehicleProfile);
    }

    private static void ensureDriverCommuteLocations(DriverProfileRepository driverProfileRepository,
                                                     User driverUser,
                                                     String homeAddress,
                                                     double homeLatitude,
                                                     double homeLongitude,
                                                     String workAddress,
                                                     double workLatitude,
                                                     double workLongitude) {
        driverProfileRepository.findByUserId(driverUser.getId()).ifPresent(driverProfile -> {
            boolean changed = false;
            if (driverProfile.getHomeLatitude() == null || driverProfile.getHomeLongitude() == null) {
                driverProfile.setHomeAddress(homeAddress);
                driverProfile.setHomeLatitude(homeLatitude);
                driverProfile.setHomeLongitude(homeLongitude);
                driverProfile.setHomeSnappedLatitude(homeLatitude);
                driverProfile.setHomeSnappedLongitude(homeLongitude);
                changed = true;
            }
            if (driverProfile.getWorkLatitude() == null || driverProfile.getWorkLongitude() == null) {
                driverProfile.setWorkAddress(workAddress);
                driverProfile.setWorkLatitude(workLatitude);
                driverProfile.setWorkLongitude(workLongitude);
                driverProfile.setWorkSnappedLatitude(workLatitude);
                driverProfile.setWorkSnappedLongitude(workLongitude);
                changed = true;
            }
            if (changed) {
                driverProfile.setUpdatedAt(LocalDateTime.now());
                driverProfileRepository.save(driverProfile);
            }
        });
    }

    private static void ensureEvents(EventRepository eventRepository, Venue venue, Company company) {
        if (eventRepository.count() > 0) {
            return;
        }

        Event individualEvent = new Event();
        individualEvent.setTitle("After Office Networking");
        individualEvent.setDescription("Open networking night for employees and friends.");
        individualEvent.setEventDate(LocalDateTime.now().plusDays(5).withHour(19).withMinute(30));
        individualEvent.setCapacity(60);
        individualEvent.setPrepaidAmount(new BigDecimal("350.00"));
        individualEvent.setVenue(venue);
        individualEvent.setContext(ContextType.INDIVIDUAL);
        individualEvent.setVisibility(EventVisibility.PUBLIC);
        individualEvent.setPaymentMode(EventPaymentMode.USER_PAID);
        eventRepository.save(individualEvent);

        Event companyEvent = new Event();
        companyEvent.setTitle("Ornek Sirket Townhall");
        companyEvent.setDescription("Internal company townhall and networking session.");
        companyEvent.setEventDate(LocalDateTime.now().plusDays(2).withHour(18).withMinute(0));
        companyEvent.setCapacity(120);
        companyEvent.setPrepaidAmount(BigDecimal.ZERO);
        companyEvent.setCompany(company);
        companyEvent.setContext(ContextType.COMPANY);
        companyEvent.setVisibility(EventVisibility.COMPANY);
        companyEvent.setPaymentMode(EventPaymentMode.COMPANY_SPONSORED);
        eventRepository.save(companyEvent);
    }

    /**
     * Bireysel (USER_PAID) etkinlik kataloğunu ve etkinliğe özel paketleri idempotent kurar.
     * Başlığa göre kontrol eder; mevcut DB sıfırlanmadan da paket/etkinlik ekler.
     */
    private static void ensureIndividualCatalog(EventRepository eventRepository, Venue venue) {
        // Mevcut "After Office Networking" varsa paketsizse paket + tür ekle.
        eventRepository.findAll().stream()
                .filter(event -> "After Office Networking".equals(event.getTitle()))
                .filter(event -> event.getPackages().isEmpty())
                .findFirst()
                .ifPresent(event -> {
                    addPackage(event, "Standart", "Etkinlik girişi ve ikram.", "350.00", false, 0);
                    addPackage(event, "Premium", "Öncelikli giriş, ikram ve ağırlama masası.", "500.00", true, 1);
                    event.setType(EventType.NETWORKING);
                    eventRepository.save(event);
                });

        // --- Tekil etkinlikler ---
        ensureCatalogEvent(eventRepository, venue,
                "Kordon Günbatımı Konseri", EventType.CONCERT,
                "Alsancak Kordon'da günbatımı eşliğinde açık hava akustik konser.",
                3, 20, 0, 200, "250.00",
                new String[][]{
                        {"Genel Giriş", "Ayakta genel alan.", "250.00", "false"},
                        {"Sahne Önü", "Sahneye yakın öncelikli alan.", "450.00", "true"},
                        {"VIP Masa", "Oturmalı VIP masa + ikram.", "900.00", "false"},
                },
                null, null);

        ensureCatalogEvent(eventRepository, venue,
                "Bostanlı Kahve Buluşması", EventType.CAFE,
                "Bostanlı sahilde küçük gruplu tanışma ve kahve buluşması.",
                2, 10, 30, 30, "90.00",
                new String[][]{
                        {"Tek Kahve", "Bir sıcak içecek dahil.", "90.00", "false"},
                        {"Kahve + Tatlı", "Sıcak içecek ve günün tatlısı.", "150.00", "true"},
                },
                null, null);

        ensureCatalogEvent(eventRepository, venue,
                "Alsancak Açık Mikrofon", EventType.NETWORKING,
                "Kısa sahne performansları ve tanışma masalarıyla açık mikrofon gecesi.",
                1, 20, 15, 60, "90.00",
                new String[][]{
                        {"İzleyici", "Etkinlik girişi.", "90.00", "false"},
                        {"Sahne + İzleyici", "Sahne sırası ve giriş.", "150.00", "true"},
                },
                null, null);

        // --- Zincir etkinlikler (çok aşamalı) ---
        // stage satırı: {başlık, mekân, not, başlangıçDakOfset, bitişDakOfset, geçiş?}
        ensureCatalogEvent(eventRepository, venue,
                "Cars & Coffee Çiğli", EventType.OTHER,
                "Çiğli'de toplanma, kısa sahil sürüşü ve kafe kapanışıyla biten araç buluşması.",
                4, 19, 0, 80, "150.00",
                new String[][]{
                        {"Genel Katılım", "Etkinlik girişi ve kafe.", "150.00", "true"},
                        {"Araçlı Katılım", "Konvoy + ayrılmış otopark + kafe.", "200.00", "false"},
                },
                "Çiğli → Bostanlı → Mavişehir",
                new String[][]{
                        {"Toplanma ve araç dizilimi", "Çiğli Ataşehir Otoparkı", "Araçlar hizalanır, ekipler tanışır.", "0", "35", null},
                        {"Sahil turu", "Bostanlı Sahil Hattı", "Konvoy halinde kısa sahil sürüşü.", "50", "85", "Konvoyla geçiş"},
                        {"Kafe buluşması", "Mavişehir Kafe", "Sürüş sonrası sohbet ve kapanış.", "100", "180", null},
                });

        ensureCatalogEvent(eventRepository, venue,
                "Halısaha + Kafe Akşamı", EventType.SPORTS,
                "Bornova halısaha maçıyla başlayan, maç çıkışında kafe sohbetiyle devam eden zincir etkinlik.",
                2, 20, 0, 24, "120.00",
                new String[][]{
                        {"İzleyici + Kafe", "Maçı izle, kafede buluş.", "120.00", "false"},
                        {"Oyuncu", "Sahada oyna + kafe.", "220.00", "true"},
                },
                "Bornova → Küçükpark",
                new String[][]{
                        {"Halısaha maçı", "Bornova Halısaha", "Takımlar kurulur ve maç oynanır.", "0", "65", null},
                        {"Maç çıkışı kafe", "Küçükpark Kafe", "Maç sonrası içecek ve sohbet.", "80", "150", "Yürüyüş / araçla geçiş"},
                });

        ensureCatalogEvent(eventRepository, venue,
                "Sahil Yoga + Brunch", EventType.WORKSHOP,
                "Bostanlı sahilde sabah yogası, ardından loft kafede birlikte brunch.",
                5, 9, 0, 25, "140.00",
                new String[][]{
                        {"Sadece Yoga", "Yoga seansı.", "140.00", "false"},
                        {"Yoga + Brunch", "Yoga seansı ve brunch masası.", "260.00", "true"},
                },
                "Bostanlı sahil → Loft kafe",
                new String[][]{
                        {"Sahil yogası", "Bostanlı Sahil", "Eğitmen eşliğinde sabah seansı.", "0", "60", null},
                        {"Brunch masası", "Bostanlı Loft", "Seans sonrası ortak brunch.", "75", "150", "Kısa yürüyüş"},
                });

        // Eski/türü boş kayıtları doldur (başlık ipucuyla; geri kalan OTHER).
        backfillEventTypes(eventRepository);
    }

    private static void backfillEventTypes(EventRepository eventRepository) {
        List<Event> toFix = eventRepository.findAll().stream()
                .filter(event -> event.getType() == null)
                .toList();
        for (Event event : toFix) {
            String title = event.getTitle() == null ? "" : event.getTitle().toLowerCase(java.util.Locale.ROOT);
            EventType type;
            if (title.contains("seminer") || title.contains("mimari")) {
                type = EventType.SEMINAR;
            } else if (title.contains("konser")) {
                type = EventType.CONCERT;
            } else if (title.contains("kahve") || title.contains("kafe")) {
                type = EventType.CAFE;
            } else if (title.contains("townhall") || title.contains("network")) {
                type = EventType.NETWORKING;
            } else if (title.contains("atölye") || title.contains("workshop")) {
                type = EventType.WORKSHOP;
            } else {
                type = EventType.OTHER;
            }
            event.setType(type);
        }
        if (!toFix.isEmpty()) {
            eventRepository.saveAll(toFix);
        }
    }

    /**
     * Şirket (COMPANY) modu etkinlik kataloğu — şirkete bağlı, sponsorlu (ücretsiz) iç etkinlikler:
     * seminerler, ekip buluşmaları, atölyeler, toplantılar ve çok aşamalı şirket günü.
     * Başlığa göre idempotent; yalnız bu şirketin üyelerine görünür (EventService company filtresi).
     */
    private static void ensureCompanyCatalog(EventRepository eventRepository, Venue venue, Company company) {
        // Her kurumsal etkinliğin bir "akış planı" (aşamalar) var; tek mekânlı olanlarda chainLabel yok.
        ensureCompanyEvent(eventRepository, venue, company,
                "Yapay Zeka & Üretkenlik Semineri", EventType.SEMINAR,
                "Günlük işte yapay zeka araçlarıyla verimlilik: canlı demolar ve örnek senaryolar.",
                3, 14, 0, 80, null,
                new String[][]{
                        {"Kayıt & karşılama", "Konferans Salonu", "Yaka kartı ve hoş geldin ikramı.", "0", "20", null},
                        {"Sunum & canlı demo", "Konferans Salonu", "AI araçlarıyla iş akışı örnekleri.", "25", "80", null},
                        {"Soru-cevap & kapanış", "Konferans Salonu", "Katılımcı soruları ve özet.", "85", "110", null},
                });

        ensureCompanyEvent(eventRepository, venue, company,
                "Çeyrek Sonu Strateji Toplantısı", EventType.NETWORKING,
                "Departman hedefleri, sonuçlar ve gelecek çeyrek planı; ardından ekip networking'i.",
                6, 16, 30, 150, null,
                new String[][]{
                        {"Açılış & çeyrek sonuçları", "Ana Salon", "Yönetim açılışı ve KPI değerlendirmesi.", "0", "40", null},
                        {"Departman sunumları", "Ana Salon", "Her departmandan kısa ilerleme sunumu.", "45", "105", null},
                        {"Networking & ikram", "Fuaye", "Serbest sohbet ve atıştırmalık.", "110", "165", null},
                });

        ensureCompanyEvent(eventRepository, venue, company,
                "Liderlik Gelişim Atölyesi", EventType.WORKSHOP,
                "Takım liderleri için uygulamalı geri bildirim ve koçluk atölyesi (kontenjan sınırlı).",
                8, 10, 0, 30, null,
                new String[][]{
                        {"Isınma & hedef belirleme", "Eğitim Odası", "Beklentiler ve gün planı.", "0", "30", null},
                        {"Vaka çalışması", "Eğitim Odası", "Gruplarla liderlik senaryoları.", "35", "110", null},
                        {"Geri bildirim & koçluk", "Eğitim Odası", "Bireysel geri bildirim turu.", "115", "165", null},
                });

        ensureCompanyEvent(eventRepository, venue, company,
                "Departman Buluşması: Kahvaltı", EventType.CAFE,
                "Departmanlar arası tanışma kahvaltısı ve serbest sohbet.",
                2, 9, 0, 40, null,
                new String[][]{
                        {"Kahvaltı & tanışma", "Teras Kafe", "Açık büfe kahvaltı ve tanışma.", "0", "45", null},
                        {"Masa rotasyonu", "Teras Kafe", "Departmanlar arası kısa sohbet turları.", "50", "90", null},
                });

        ensureCompanyEvent(eventRepository, venue, company,
                "Yeni Başlayanlar Oryantasyonu", EventType.SEMINAR,
                "Yeni çalışanlar için şirket, sistemler ve ekip tanışma oturumu.",
                4, 10, 0, 25, null,
                new String[][]{
                        {"Karşılama & şirket tanıtımı", "Toplantı Odası A", "Vizyon, değerler ve organizasyon.", "0", "40", null},
                        {"Sistem & araç eğitimi", "Toplantı Odası A", "İç sistemler ve uygulama kullanımı.", "45", "105", null},
                        {"Ekip tanışması & ofis turu", "Ofis Katı", "Ekiplerle tanışma ve ofis gezisi.", "110", "160", "Kat geçişi"},
                });

        ensureCompanyEvent(eventRepository, venue, company,
                "Mühendislik Demo Günü", EventType.WORKSHOP,
                "Ekiplerin ürün ve POC demolarını paylaştığı teknik buluşma.",
                7, 13, 30, 60, null,
                new String[][]{
                        {"Lightning talks", "İnovasyon Lab", "5 dakikalık hızlı teknik sunumlar.", "0", "45", null},
                        {"Canlı demo oturumu", "İnovasyon Lab", "Ekiplerin ürün/POC demoları.", "50", "120", null},
                        {"Tartışma & retro", "İnovasyon Lab", "Öğrenimler ve sonraki adımlar.", "125", "165", null},
                });

        ensureCompanyEvent(eventRepository, venue, company,
                "Yıl Sonu Değerlendirme & Ödül Töreni", EventType.NETWORKING,
                "Yılın değerlendirmesi, ekip ödülleri ve kutlama gecesi.",
                10, 18, 0, 200, null,
                new String[][]{
                        {"Karşılama kokteyli", "Balo Salonu Fuaye", "Karşılama içeceği ve networking.", "0", "40", null},
                        {"Yıl değerlendirmesi", "Balo Salonu", "Yıl boyu başarıların sunumu.", "45", "90", null},
                        {"Ödül töreni", "Balo Salonu", "Yıl yıldızları ve takım ödülleri.", "95", "140", null},
                        {"Kapanış & kutlama", "Balo Salonu", "Serbest program ve kutlama.", "145", "220", null},
                });

        // Çok mekânlı zincir kurumsal etkinlik (chainLabel ile "Zincir" rozeti)
        ensureCompanyEvent(eventRepository, venue, company,
                "İnovasyon Günü", EventType.OTHER,
                "Gün boyu süren iç inovasyon etkinliği: açılış konuşması, paralel atölyeler ve kapanış kokteyli.",
                12, 9, 30, 100, "Açılış → Atölyeler → Kokteyl",
                new String[][]{
                        {"Açılış konuşması", "Ana Salon", "Vizyon paylaşımı ve günün akışı.", "0", "60", null},
                        {"Atölye oturumları", "Toplantı Katı", "Paralel ürün ve teknoloji atölyeleri.", "75", "240", "Kat geçişi"},
                        {"Kapanış kokteyli", "Teras", "Ödüller ve networking kokteyli.", "260", "360", null},
                });
    }

    /** Sponsorlu (ücretsiz, paketsiz) şirket etkinliği kısayolu. */
    private static void ensureCompanyEvent(EventRepository eventRepository, Venue venue, Company company,
                                           String title, EventType type, String description,
                                           int daysAhead, int hour, int minute, int capacity,
                                           String chainLabel, String[][] stages) {
        ensureCatalogEvent(eventRepository, venue, company,
                ContextType.COMPANY, EventVisibility.COMPANY, EventPaymentMode.COMPANY_SPONSORED,
                title, type, description, daysAhead, hour, minute, capacity, "0.00",
                new String[0][], chainLabel, stages);
    }

    private static void ensureCatalogEvent(EventRepository eventRepository, Venue venue,
                                           String title, EventType type, String description,
                                           int daysAhead, int hour, int minute,
                                           int capacity, String prepaidAmount,
                                           String[][] packages,
                                           String chainLabel, String[][] stages) {
        // Bireysel katalog: herkese açık, kullanıcı ödemeli, şirketsiz.
        ensureCatalogEvent(eventRepository, venue, null,
                ContextType.INDIVIDUAL, EventVisibility.PUBLIC, EventPaymentMode.USER_PAID,
                title, type, description, daysAhead, hour, minute, capacity, prepaidAmount,
                packages, chainLabel, stages);
    }

    private static void ensureCatalogEvent(EventRepository eventRepository, Venue venue, Company company,
                                           ContextType context, EventVisibility visibility, EventPaymentMode paymentMode,
                                           String title, EventType type, String description,
                                           int daysAhead, int hour, int minute,
                                           int capacity, String prepaidAmount,
                                           String[][] packages,
                                           String chainLabel, String[][] stages) {
        boolean exists = eventRepository.findAll().stream()
                .anyMatch(event -> title.equals(event.getTitle()));
        if (exists) {
            return;
        }

        Event event = new Event();
        event.setTitle(title);
        event.setType(type);
        event.setDescription(description);
        event.setEventDate(LocalDateTime.now().plusDays(daysAhead).withHour(hour).withMinute(minute).withSecond(0).withNano(0));
        event.setCapacity(capacity);
        event.setPrepaidAmount(new BigDecimal(prepaidAmount));
        event.setVenue(venue);
        event.setCompany(company);
        event.setContext(context);
        event.setVisibility(visibility);
        event.setPaymentMode(paymentMode);
        event.setChainLabel(chainLabel);

        for (int i = 0; i < packages.length; i++) {
            String[] pkg = packages[i];
            addPackage(event, pkg[0], pkg[1], pkg[2], Boolean.parseBoolean(pkg[3]), i);
        }
        if (stages != null) {
            for (int i = 0; i < stages.length; i++) {
                String[] s = stages[i];
                String transfer = s.length > 5 ? s[5] : null;
                addStage(event, s[0], s[1], s[2], transfer,
                        Integer.parseInt(s[3]), Integer.parseInt(s[4]), i);
            }
        }
        eventRepository.save(event);
    }

    private static void addStage(Event event, String title, String venue, String note, String transfer,
                                 int startOffsetMin, int endOffsetMin, int sortOrder) {
        EventStage stage = new EventStage();
        stage.setEvent(event);
        stage.setTitle(title);
        stage.setVenue(venue);
        stage.setNote(note);
        stage.setTransfer(transfer);
        stage.setStartTime(event.getEventDate().plusMinutes(startOffsetMin));
        stage.setEndTime(endOffsetMin >= 0 ? event.getEventDate().plusMinutes(endOffsetMin) : null);
        stage.setSortOrder(sortOrder);
        event.getStages().add(stage);
    }

    private static void addPackage(Event event, String name, String description,
                                   String price, boolean recommended, int sortOrder) {
        EventPackage pkg = new EventPackage();
        pkg.setEvent(event);
        pkg.setName(name);
        pkg.setDescription(description);
        pkg.setPrice(new BigDecimal(price));
        pkg.setRecommended(recommended);
        pkg.setSortOrder(sortOrder);
        event.getPackages().add(pkg);
    }

    private static void ensureStops(VirtualStopRepository virtualStopRepository,
                                    Company company,
                                    EventRepository eventRepository) {
        Event companyEvent = eventRepository.findAll().stream()
                .filter(event -> event.getContext() == ContextType.COMPANY)
                .findFirst()
                .orElse(null);

        upsertStop(virtualStopRepository, "Kadikoy Rihtim", StopType.PUBLIC, 40.9927, 29.0277, 200, null, null);
        upsertStop(virtualStopRepository, "Besiktas Iskele", StopType.PUBLIC, 41.0422, 29.0055, 200, null, null);
        upsertStop(virtualStopRepository, "Ornek Sirket Genel Merkez", StopType.COMPANY, 41.1106, 29.0192, 180, company, null);
        upsertStop(virtualStopRepository, "Maslak Pickup", StopType.COMPANY, 41.1118, 29.0218, 180, company, null);

        upsertStop(virtualStopRepository, "Menemen Gar", StopType.PUBLIC, 38.6076, 27.0703, 200, null, null);
        upsertStop(virtualStopRepository, "Menemen Devlet Hastanesi", StopType.PUBLIC, 38.5991, 27.0775, 180, null, null);
        upsertStop(virtualStopRepository, "Cigli Koprualti", StopType.PUBLIC, 38.4962, 27.0742, 180, null, null);
        upsertStop(virtualStopRepository, "Cigli Itfaiye", StopType.PUBLIC, 38.4902, 27.0831, 180, null, null);
        upsertStop(virtualStopRepository, "Ayyildiz", StopType.PUBLIC, 38.4847, 27.1026, 180, null, null);
        upsertStop(virtualStopRepository, "Atasehir Kavsagi", StopType.PUBLIC, 38.4868, 27.0994, 160, null, null);
        upsertStop(virtualStopRepository, "Canakkale Asfalti", StopType.PUBLIC, 38.4841, 27.1128, 160, null, null);
        upsertStop(virtualStopRepository, "Bayrakli Ust Gecit", StopType.PUBLIC, 38.464172, 27.162386, 160, null, null);
        upsertStop(virtualStopRepository, "Naldoken Merkez", StopType.PUBLIC, 38.4766, 27.1768, 180, null, null);
        upsertStop(virtualStopRepository, "Alaybey Iskele", StopType.PUBLIC, 38.4601, 27.1271, 180, null, null);
        upsertStop(virtualStopRepository, "Bornova Metro", StopType.PUBLIC, 38.4667, 27.2145, 180, null, null);
        upsertStop(virtualStopRepository, "Ege Universitesi Hastane", StopType.PUBLIC, 38.4589, 27.2231, 160, null, null);
        upsertStop(virtualStopRepository, "Turkcell Merkez", StopType.PUBLIC, 38.449085235596, 27.204824447632, 180, null, null);
        upsertStop(virtualStopRepository, "Bornova Kampus", StopType.COMPANY, 38.4682, 27.2164, 180, company, null);
        upsertStop(virtualStopRepository, "Cigli Aktarma", StopType.COMPANY, 38.4939, 27.0786, 160, company, null);
        upsertStop(virtualStopRepository, "Anadolu Caddesi Giris", StopType.COMPANY, 38.4808, 27.1372, 160, company, null);

        if (companyEvent != null) {
            upsertStop(virtualStopRepository, "Townhall Salonu", StopType.EVENT, 41.1098, 29.0189, 120, company, companyEvent);
        }
    }

    private static void upsertStop(VirtualStopRepository virtualStopRepository,
                                   String name,
                                   StopType stopType,
                                   double latitude,
                                   double longitude,
                                   int radiusMeters,
                                   Company company,
                                   Event event) {
        VirtualStop stop = virtualStopRepository.findFirstByName(name)
                .orElseGet(() -> createStop(name, stopType, latitude, longitude, radiusMeters, company, event));

        stop.setName(name);
        stop.setStopType(stopType);
        stop.setLatitude(latitude);
        stop.setLongitude(longitude);
        stop.setRadiusMeters(radiusMeters);
        stop.setActive(true);
        stop.setCompany(company);
        stop.setEvent(event);
        virtualStopRepository.save(stop);
    }

    private static VirtualStop createStop(String name,
                                          StopType stopType,
                                          double latitude,
                                          double longitude,
                                          int radiusMeters,
                                          Company company,
                                          Event event) {
        VirtualStop stop = new VirtualStop();
        stop.setName(name);
        stop.setStopType(stopType);
        stop.setLatitude(latitude);
        stop.setLongitude(longitude);
        stop.setRadiusMeters(radiusMeters);
        stop.setActive(true);
        stop.setCompany(company);
        stop.setEvent(event);
        return stop;
    }

    private static void removeLegacySeedRoutes(RouteOfferRepository routeOfferRepository,
                                               RideRequestRepository rideRequestRepository,
                                               DriverPointTransactionRepository driverPointTransactionRepository,
                                               User driverUser) {
        List<RouteOffer> legacyRoutes = routeOfferRepository.findAllByOrderByDepartureTimeAsc().stream()
                .filter(route -> route.getDriver() != null && route.getDriver().getId() != null)
                .filter(route -> route.getDriver().getId().equals(driverUser.getId()))
                .filter(route -> route.getNotes() != null && LEGACY_SEEDED_ROUTE_NOTES.contains(route.getNotes()))
                .collect(Collectors.toList());

        if (legacyRoutes.isEmpty()) {
            return;
        }

        List<RideRequest> legacyRideRequests = legacyRoutes.stream()
                .flatMap(route -> rideRequestRepository.findAllByRouteOfferId(route.getId()).stream())
                .collect(Collectors.toList());

        List<Long> legacyRideRequestIds = legacyRideRequests.stream()
                .map(RideRequest::getId)
                .filter(id -> id != null)
                .collect(Collectors.toList());

        if (!legacyRideRequestIds.isEmpty()) {
            driverPointTransactionRepository.deleteAllByRideRequestIdIn(legacyRideRequestIds);
            rideRequestRepository.deleteAll(legacyRideRequests);
        }

        routeOfferRepository.deleteAll(legacyRoutes);
    }

    private static void cleanupTransportDemoData(UserRepository userRepository,
                                                 CompanyMembershipRepository companyMembershipRepository,
                                                 DriverProfileRepository driverProfileRepository,
                                                 SubscriptionRepository subscriptionRepository,
                                                 StopSuggestionRepository stopSuggestionRepository,
                                                 RouteOfferRepository routeOfferRepository,
                                                 RideRequestRepository rideRequestRepository,
                                                 TripSessionRepository tripSessionRepository,
                                                 DriverPointTransactionRepository driverPointTransactionRepository,
                                                 VirtualStopRepository virtualStopRepository) {
        Set<Long> demoUserIds = TRANSPORT_DEMO_USER_EMAILS.stream()
                .map(userRepository::findByEmail)
                .flatMap(java.util.Optional::stream)
                .map(User::getId)
                .filter(id -> id != null)
                .collect(Collectors.toSet());

        List<RouteOffer> demoRoutes = routeOfferRepository.findAllByOrderByDepartureTimeAsc().stream()
                .filter(route -> route.getId() != null)
                .filter(route -> route.getDriver() != null && route.getDriver().getId() != null)
                .filter(route -> demoUserIds.contains(route.getDriver().getId())
                        // Set.of(...).contains(null) NPE firlatir: notsuz rota acilisi cokertmesin
                        || (route.getNotes() != null && LEGACY_SEEDED_ROUTE_NOTES.contains(route.getNotes())))
                .collect(Collectors.toList());

        List<RideRequest> demoRideRequests = demoRoutes.stream()
                .flatMap(route -> rideRequestRepository.findAllByRouteOfferId(route.getId()).stream())
                .collect(Collectors.toList());

        demoUserIds.forEach(userId -> rideRequestRepository.findAllByPassengerIdOrderByCreatedAtDesc(userId)
                .forEach(request -> {
                    if (demoRideRequests.stream().noneMatch(existing -> existing.getId().equals(request.getId()))) {
                        demoRideRequests.add(request);
                    }
                }));

        List<Long> rideRequestIds = demoRideRequests.stream()
                .map(RideRequest::getId)
                .filter(id -> id != null)
                .collect(Collectors.toList());

        if (!rideRequestIds.isEmpty()) {
            driverPointTransactionRepository.deleteAllByRideRequestIdIn(rideRequestIds);
            rideRequestRepository.deleteAll(demoRideRequests);
        }

        List<Long> routeIds = demoRoutes.stream()
                .map(RouteOffer::getId)
                .filter(id -> id != null)
                .collect(Collectors.toList());
        if (!routeIds.isEmpty()) {
            tripSessionRepository.deleteAllByRouteOffer_IdIn(routeIds);
            routeOfferRepository.deleteAll(demoRoutes);
        }

        // Yalnizca kullanilmayan gecici duraklar: gercek kullanicilarin rotalari/talepleri bunlara
        // bagli olabilir; silmeye calismak FK hatasiyla uygulamanin acilmasini engelliyordu.
        List<VirtualStop> temporaryStops = virtualStopRepository.findUnreferencedTemporaryStops();
        if (!temporaryStops.isEmpty()) {
            virtualStopRepository.deleteAll(temporaryStops);
        }

        if (!demoUserIds.isEmpty()) {
            List<Long> driverProfileIds = driverProfileRepository.findAllByUser_IdIn(demoUserIds).stream()
                    .map(DriverProfile::getId)
                    .filter(id -> id != null)
                    .collect(Collectors.toList());
            if (!driverProfileIds.isEmpty()) {
                driverPointTransactionRepository.deleteAllByDriverProfile_IdIn(driverProfileIds);
            }
            driverProfileRepository.deleteAll(driverProfileRepository.findAllByUser_IdIn(demoUserIds));
            stopSuggestionRepository.deleteAllByUser_IdIn(demoUserIds);
            subscriptionRepository.deleteAllByUser_IdIn(demoUserIds);
            companyMembershipRepository.deleteAllByUser_IdIn(demoUserIds);
        }
    }

    private static void resetTransportScenarioData(UserRepository userRepository,
                                                   RideRequestRepository rideRequestRepository,
                                                   DriverPointTransactionRepository driverPointTransactionRepository,
                                                   VirtualStopRepository virtualStopRepository,
                                                   User route800Driver) {
        List<RideRequest> scenarioRideRequests = rideRequestRepository
                .findAllByRouteOffer_Driver_IdOrderByCreatedAtDesc(route800Driver.getId())
                .stream()
                .collect(Collectors.toList());

        LEGACY_SCENARIO_PASSENGER_EMAILS.stream()
                .map(userRepository::findByEmail)
                .flatMap(java.util.Optional::stream)
                .forEach(passenger -> rideRequestRepository.findAllByPassengerIdOrderByCreatedAtDesc(passenger.getId())
                        .forEach(request -> {
                            if (scenarioRideRequests.stream().noneMatch(existing -> existing.getId().equals(request.getId()))) {
                                scenarioRideRequests.add(request);
                            }
                        }));

        List<Long> rideRequestIds = scenarioRideRequests.stream()
                .map(RideRequest::getId)
                .filter(id -> id != null)
                .collect(Collectors.toList());

        if (!rideRequestIds.isEmpty()) {
            driverPointTransactionRepository.deleteAllByRideRequestIdIn(rideRequestIds);
            rideRequestRepository.deleteAll(scenarioRideRequests);
        }

        // Yalnizca kullanilmayan gecici duraklar: gercek kullanicilarin rotalari/talepleri bunlara
        // bagli olabilir; silmeye calismak FK hatasiyla uygulamanin acilmasini engelliyordu.
        List<VirtualStop> temporaryStops = virtualStopRepository.findUnreferencedTemporaryStops();
        if (!temporaryStops.isEmpty()) {
            virtualStopRepository.deleteAll(temporaryStops);
        }
    }

    private static void ensureTransportScenarioRoute(RouteOfferRepository routeOfferRepository,
                                                     RideRequestRepository rideRequestRepository,
                                                     TripSessionRepository tripSessionRepository,
                                                     VirtualStopRepository virtualStopRepository,
                                                     User driverUser,
                                                     User bayrakliPassenger) {
        VirtualStop originStop = requireStopByName(virtualStopRepository, "Menemen Gar");
        VirtualStop destinationStop = requireStopByName(virtualStopRepository, "Turkcell Merkez");
        VirtualStop bayrakliStop = requireStopByName(virtualStopRepository, "Bayrakli Ust Gecit");

        RouteOffer routeOffer = routeOfferRepository
                .findFirstByDriver_IdAndContextAndOriginStop_IdAndDestinationStop_IdOrderByDepartureTimeDesc(
                        driverUser.getId(),
                        ContextType.INDIVIDUAL,
                        originStop.getId(),
                        destinationStop.getId()
                )
                .orElseGet(RouteOffer::new);

        routeOffer.setDriver(driverUser);
        routeOffer.setContext(ContextType.INDIVIDUAL);
        routeOffer.setDepartureTime(LocalDateTime.now().plusMinutes(45));
        routeOffer.setOriginStop(originStop);
        routeOffer.setDestinationStop(destinationStop);
        routeOffer.setAvailableSeats(4);
        routeOffer.setCompanyOnly(false);
        routeOffer.setCompany(null);
        routeOffer.setEvent(null);
        routeOffer.setNotes("800 test rotasi Menemen - Cigli - Anadolu - Bornova - Turkcell");
        routeOffer.setRoutePathJson(ROUTE_800_PATH_JSON);
        routeOffer.setRouteDistanceMeters(49_000);
        routeOffer.setRouteDurationSeconds(3_900);
        routeOffer.setRoutingProvider("seed-eshot-800");
        routeOffer.setRoutingComputedAt(LocalDateTime.now());

        RouteOffer savedRouteOffer = routeOfferRepository.save(routeOffer);
        ensureStartedTrip(tripSessionRepository, savedRouteOffer, driverUser);
        ensureBayrakliApprovedRideRequest(
                rideRequestRepository,
                savedRouteOffer,
                bayrakliPassenger,
                bayrakliStop,
                destinationStop
        );
    }

    private static void ensureBayrakliApprovedRideRequest(RideRequestRepository rideRequestRepository,
                                                          RouteOffer routeOffer,
                                                          User passenger,
                                                          VirtualStop bayrakliStop,
                                                          VirtualStop destinationStop) {
        boolean alreadyExists = routeOffer.getId() != null
                && rideRequestRepository.findAllByRouteOfferId(routeOffer.getId()).stream()
                .anyMatch(request -> request.getPassenger().getId().equals(passenger.getId())
                        && request.getStatus() == RideRequestStatus.APPROVED);

        if (alreadyExists) {
            return;
        }

        RideRequest rideRequest = new RideRequest();
        rideRequest.setRouteOffer(routeOffer);
        rideRequest.setPassenger(passenger);
        rideRequest.setContext(routeOffer.getContext());
        rideRequest.setOriginStop(bayrakliStop);
        rideRequest.setDestinationStop(destinationStop);
        rideRequest.setRequestedSeats(1);
        rideRequest.setRequestedPickupLatitude(bayrakliStop.getLatitude());
        rideRequest.setRequestedPickupLongitude(bayrakliStop.getLongitude());
        rideRequest.setRequestedDestinationLatitude(destinationStop.getLatitude());
        rideRequest.setRequestedDestinationLongitude(destinationStop.getLongitude());
        rideRequest.setPickupWalkMeters(0);
        rideRequest.setDestinationWalkMeters(0);
        rideRequest.setPickupRouteOffsetMeters(36_500);
        rideRequest.setDropoffRouteOffsetMeters(49_000);
        rideRequest.setMatchQuality("EXCELLENT");
        rideRequest.setMatchProvider("seed-eshot-800");
        rideRequest.setStatus(RideRequestStatus.APPROVED);
        rideRequest.setCreatedAt(LocalDateTime.now().minusMinutes(2));
        rideRequestRepository.save(rideRequest);
    }

    private static void ensureStartedTrip(TripSessionRepository tripSessionRepository,
                                          RouteOffer routeOffer,
                                          User driverUser) {
        if (routeOffer.getId() != null
                && tripSessionRepository.findFirstByRouteOffer_IdAndStatusOrderByStartedAtDesc(
                routeOffer.getId(),
                TripSessionStatus.STARTED
        ).isPresent()) {
            return;
        }

        TripSession tripSession = new TripSession();
        tripSession.setRouteOffer(routeOffer);
        tripSession.setDriver(driverUser);
        tripSession.setStatus(TripSessionStatus.STARTED);
        tripSession.setStartedAt(LocalDateTime.now().minusMinutes(3));
        tripSessionRepository.save(tripSession);
    }

    private static void ensureActiveSubscription(SubscriptionRepository subscriptionRepository,
                                                 User user,
                                                 SubscriptionPlan plan) {
        if (subscriptionRepository.findFirstByUserIdAndStatusOrderByEndDateDesc(user.getId(), "ACTIVE").isPresent()) {
            return;
        }

        Subscription subscription = new Subscription();
        subscription.setUser(user);
        subscription.setPlan(plan);
        subscription.setStatus("ACTIVE");
        subscription.setStartDate(LocalDateTime.now().minusDays(1));
        subscription.setEndDate(LocalDateTime.now().plusWeeks(2));
        subscriptionRepository.save(subscription);
    }

    private static VirtualStop requireStopByName(VirtualStopRepository virtualStopRepository, String name) {
        return virtualStopRepository.findFirstByName(name)
                .orElseThrow(() -> new IllegalStateException("Seed stop not found: " + name));
    }

}
