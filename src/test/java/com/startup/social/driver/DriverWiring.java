package com.startup.social.driver;

import com.startup.social.audit.Decisions;
import com.startup.social.notice.Notices;
import com.startup.social.repository.DriverProfileRepository;
import com.startup.social.repository.VehicleProfileRepository;
import com.startup.social.transport.road.RoadSnapService;

import static org.mockito.Mockito.mock;

/** Birim testleri için: modülü Spring olmadan kurar. */
public final class DriverWiring {

    private DriverWiring() {
    }

    public static Drivers drivers(DriverProfileRepository profiles) {
        return new DriverService(profiles, mock(VehicleProfileRepository.class), mock(RoadSnapService.class),
                mock(Decisions.class), mock(Notices.class));
    }
}
