package com.startup.social.demo;

import com.startup.social.entity.Company;
import com.startup.social.entity.CompanyMembership;
import com.startup.social.entity.ContextType;
import com.startup.social.entity.DriverApplicationStatus;
import com.startup.social.entity.DriverProfile;
import com.startup.social.entity.Subscription;
import com.startup.social.entity.SubscriptionPlan;
import com.startup.social.entity.User;
import com.startup.social.entity.VehicleProfile;
import com.startup.social.entity.Venue;
import com.startup.social.repository.CompanyMembershipRepository;
import com.startup.social.repository.CompanyRepository;
import com.startup.social.repository.DriverProfileRepository;
import com.startup.social.repository.SubscriptionPlanRepository;
import com.startup.social.repository.SubscriptionRepository;
import com.startup.social.repository.UserRepository;
import com.startup.social.repository.VehicleProfileRepository;
import com.startup.social.repository.VenueRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Yerel geliştirme ve testler için demo hesaplar (parola 123456) ve örnek veri.
 * GÜVENLİK: yalnızca APP_SEED_DEMO_DATA_ENABLED=true iken yüklenir; yayında bu paketten hiçbir şey çalışmaz.
 * Tekrar çalışması güvenlidir. Bkz. demo/README.md.
 */
@Component
@ConditionalOnProperty(name = "app.seed.demo-data.enabled", havingValue = "true")
public class DemoData implements ApplicationRunner {

    private static final String COMPANY_CODE = "ORNEKSIRKET";
    private static final String DOMAIN = "@ornek-sirket.example";
    private static final String PASSWORD = "123456";

    private final CompanyRepository companies;
    private final CompanyMembershipRepository memberships;
    private final VenueRepository venues;
    private final UserRepository users;
    private final DriverProfileRepository driverProfiles;
    private final VehicleProfileRepository vehicles;
    private final SubscriptionPlanRepository plans;
    private final SubscriptionRepository subscriptions;
    private final PasswordEncoder passwordEncoder;
    private final DemoEvents demoEvents;
    private final DemoStops demoStops;
    private final DemoRide demoRide;
    private final boolean rideEnabled;
    private final boolean adminEnabled;

    DemoData(CompanyRepository companies, CompanyMembershipRepository memberships, VenueRepository venues,
             UserRepository users, DriverProfileRepository driverProfiles, VehicleProfileRepository vehicles,
             SubscriptionPlanRepository plans, SubscriptionRepository subscriptions, PasswordEncoder passwordEncoder,
             DemoEvents demoEvents, DemoStops demoStops, DemoRide demoRide,
             @Value("${app.seed.transport-demo.enabled:false}") boolean rideEnabled,
             @Value("${app.seed.demo-admin.enabled:false}") boolean adminEnabled) {
        this.companies = companies;
        this.memberships = memberships;
        this.venues = venues;
        this.users = users;
        this.driverProfiles = driverProfiles;
        this.vehicles = vehicles;
        this.plans = plans;
        this.subscriptions = subscriptions;
        this.passwordEncoder = passwordEncoder;
        this.demoEvents = demoEvents;
        this.demoStops = demoStops;
        this.demoRide = demoRide;
        this.rideEnabled = rideEnabled;
        this.adminEnabled = adminEnabled;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        Company company = companies.findByCode(COMPANY_CODE).orElseGet(this::createCompany);
        Venue venue = venues.findAll().stream().findFirst().orElseGet(this::createVenue);
        SubscriptionPlan weekly = plans.findByName("Haftalik Ulasim")
                .orElseThrow(() -> new IllegalStateException("Subscription plans are missing (Flyway V2)"));

        User demo = user("demo", "Demo Calisan", "05550000001");
        member(demo, company, "Urun", "Uzman");
        subscribe(demo, weekly);
        if (adminEnabled) {
            user("yonetici", "Demo Yonetici", "05550000003").setRole("ADMIN");
        }
        demoEvents.ensure(venue, company);
        demoStops.ensure(company);

        if (rideEnabled) {
            createRide(company, weekly);
        }
    }

    private void createRide(Company company, SubscriptionPlan weekly) {
        User driver = user("driver", "Demo Surucu", "05550000002");
        User driver800 = user("driver800", "800 Hat Surucusu", "05550000080");
        User koprualti = user("yolcu.koprualti", "Koprualti Test Yolcusu", "05550000081");
        User anadolu = user("yolcu.anadolu", "Anadolu Test Yolcusu", "05550000082");
        User bornova = user("yolcu.bornova", "Bornova Test Yolcusu", "05550000083");
        User bayrakli = user("yolcu.bayrakli", "Bayrakli Test Yolcusu", "05550000084");
        List<User> all = List.of(driver, driver800, koprualti, anadolu, bornova, bayrakli);

        demoRide.closeOld(all);
        member(driver, company, "Operasyon", "Surucu");
        driver(driver, "34DRIVER2026", "35ORN001", 3, true, 8, 64);
        DriverProfile profile = driver(driver800, "35ESHOT800", "35ORN800", 4, false, 12, 120);
        commute(profile);
        all.forEach(user -> subscribe(user, weekly));
        demoRide.create(driver800, bayrakli);
    }

    private Company createCompany() {
        Company company = new Company();
        company.setName("Ornek Sirket");
        company.setCode(COMPANY_CODE);
        company.setDescription("Employee social and transport ecosystem");
        return companies.save(company);
    }

    private Venue createVenue() {
        Venue venue = new Venue();
        venue.setName("Konferans Salonu");
        venue.setAddress("Maslak, Istanbul");
        venue.setContactEmail("hello@afteroffice.house");
        venue.setAcceptsDriverPoints(true);
        return venues.save(venue);
    }

    private User user(String name, String fullName, String phone) {
        String email = name + DOMAIN;
        return users.findByEmail(email).orElseGet(() -> {
            User user = new User();
            user.setFullName(fullName);
            user.setEmail(email);
            user.setPhone(phone);
            user.setPassword(passwordEncoder.encode(PASSWORD));
            user.setRole("USER");
            user.setActiveContext(ContextType.INDIVIDUAL);
            return users.save(user);
        });
    }

    private void member(User user, Company company, String department, String title) {
        if (memberships.existsByUserIdAndActiveTrue(user.getId())) {
            return;
        }
        CompanyMembership membership = new CompanyMembership();
        membership.setUser(user);
        membership.setCompany(company);
        membership.setDepartment(department);
        membership.setEmployeeTitle(title);
        membership.setActive(true);
        memberships.save(membership);
    }

    private void subscribe(User user, SubscriptionPlan plan) {
        if (subscriptions.findFirstByUserIdAndStatusOrderByEndDateDesc(user.getId(), "ACTIVE").isPresent()) {
            return;
        }
        Subscription subscription = new Subscription();
        subscription.setUser(user);
        subscription.setPlan(plan);
        subscription.setStatus("ACTIVE");
        subscription.setStartDate(LocalDateTime.now().minusDays(1));
        subscription.setEndDate(LocalDateTime.now().plusWeeks(2));
        subscriptions.save(subscription);
    }

    private DriverProfile driver(User user, String license, String plate, int seats, boolean managedByCompany,
                                 int pointsPerPassenger, int balance) {
        return driverProfiles.findByUserId(user.getId()).orElseGet(() -> {
            DriverProfile profile = new DriverProfile();
            profile.setUser(user);
            profile.setLicenseNumber(license);
            profile.setCompanyOnly(false);
            profile.setManagedByCompany(managedByCompany);
            profile.setRewardProgramEnabled(true);
            profile.setRewardPointsPerPassenger(pointsPerPassenger);
            profile.setRewardPointBalance(balance);
            profile.setTotalRewardPointsEarned(balance);
            profile.setTotalRewardPointsSpent(0);
            profile.setPointValueInTry(1);
            profile.setStatus(DriverApplicationStatus.APPROVED);
            profile.setApprovalNotes("Demo driver");
            profile.setUpdatedAt(LocalDateTime.now());
            DriverProfile saved = driverProfiles.save(profile);

            VehicleProfile vehicle = new VehicleProfile();
            vehicle.setDriverProfile(saved);
            vehicle.setPlateNumber(plate);
            vehicle.setSeatCount(seats);
            vehicle.setVehicleType("Sedan");
            vehicle.setBrandModel("Toyota Corolla");
            vehicle.setColor("Beyaz");
            vehicle.setInsurancePolicyNumber("POLICY-2026-001");
            vehicles.save(vehicle);
            return saved;
        });
    }

    private void commute(DriverProfile profile) {
        profile.setHomeAddress("Menemen Gar");
        profile.setHomeLatitude(38.6076);
        profile.setHomeLongitude(27.0703);
        profile.setHomeSnappedLatitude(38.6076);
        profile.setHomeSnappedLongitude(27.0703);
        profile.setWorkAddress("Turkcell Merkez");
        profile.setWorkLatitude(38.449085235596);
        profile.setWorkLongitude(27.204824447632);
        profile.setWorkSnappedLatitude(38.449085235596);
        profile.setWorkSnappedLongitude(27.204824447632);
        driverProfiles.save(profile);
    }
}
