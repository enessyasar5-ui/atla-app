package com.startup.social.demo;

import com.startup.social.entity.Company;
import com.startup.social.entity.ContextType;
import com.startup.social.entity.Event;
import com.startup.social.entity.StopType;
import com.startup.social.entity.VirtualStop;
import com.startup.social.repository.EventRepository;
import com.startup.social.repository.VirtualStopRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Demo durakları. */
@Component
@ConditionalOnProperty(name = "app.seed.demo-data.enabled", havingValue = "true")
class DemoStops {

    private final VirtualStopRepository stops;
    private final EventRepository events;

    DemoStops(VirtualStopRepository stops, EventRepository events) {
        this.stops = stops;
        this.events = events;
    }

    void ensure(Company company) {
        upsert("Kadikoy Rihtim", StopType.PUBLIC, 40.9927, 29.0277, 200, null, null);
        upsert("Besiktas Iskele", StopType.PUBLIC, 41.0422, 29.0055, 200, null, null);
        upsert("Ornek Sirket Genel Merkez", StopType.COMPANY, 41.1106, 29.0192, 180, company, null);
        upsert("Maslak Pickup", StopType.COMPANY, 41.1118, 29.0218, 180, company, null);

        upsert("Menemen Gar", StopType.PUBLIC, 38.6076, 27.0703, 200, null, null);
        upsert("Menemen Devlet Hastanesi", StopType.PUBLIC, 38.5991, 27.0775, 180, null, null);
        upsert("Cigli Koprualti", StopType.PUBLIC, 38.4962, 27.0742, 180, null, null);
        upsert("Cigli Itfaiye", StopType.PUBLIC, 38.4902, 27.0831, 180, null, null);
        upsert("Ayyildiz", StopType.PUBLIC, 38.4847, 27.1026, 180, null, null);
        upsert("Atasehir Kavsagi", StopType.PUBLIC, 38.4868, 27.0994, 160, null, null);
        upsert("Canakkale Asfalti", StopType.PUBLIC, 38.4841, 27.1128, 160, null, null);
        upsert("Bayrakli Ust Gecit", StopType.PUBLIC, 38.464172, 27.162386, 160, null, null);
        upsert("Naldoken Merkez", StopType.PUBLIC, 38.4766, 27.1768, 180, null, null);
        upsert("Alaybey Iskele", StopType.PUBLIC, 38.4601, 27.1271, 180, null, null);
        upsert("Bornova Metro", StopType.PUBLIC, 38.4667, 27.2145, 180, null, null);
        upsert("Ege Universitesi Hastane", StopType.PUBLIC, 38.4589, 27.2231, 160, null, null);
        upsert("Turkcell Merkez", StopType.PUBLIC, 38.449085235596, 27.204824447632, 180, null, null);
        upsert("Bornova Kampus", StopType.COMPANY, 38.4682, 27.2164, 180, company, null);
        upsert("Cigli Aktarma", StopType.COMPANY, 38.4939, 27.0786, 160, company, null);
        upsert("Anadolu Caddesi Giris", StopType.COMPANY, 38.4808, 27.1372, 160, company, null);

        events.findAll().stream()
                .filter(event -> event.getContext() == ContextType.COMPANY)
                .findFirst()
                .ifPresent(event -> upsert("Townhall Salonu", StopType.EVENT, 41.1098, 29.0189, 120, company, event));
    }

    VirtualStop require(String name) {
        return stops.findFirstByName(name)
                .orElseThrow(() -> new IllegalStateException("Demo stop not found: " + name));
    }

    private void upsert(String name, StopType type, double latitude, double longitude, int radiusMeters,
                        Company company, Event event) {
        VirtualStop stop = stops.findFirstByName(name).orElseGet(VirtualStop::new);
        stop.setName(name);
        stop.setStopType(type);
        stop.setLatitude(latitude);
        stop.setLongitude(longitude);
        stop.setRadiusMeters(radiusMeters);
        stop.setActive(true);
        stop.setCompany(company);
        stop.setEvent(event);
        stops.save(stop);
    }
}
