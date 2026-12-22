package com.startup.social.event;

import com.startup.social.repository.CompanyMembershipRepository;
import com.startup.social.repository.CompanyRepository;
import com.startup.social.repository.EventRepository;
import com.startup.social.repository.ReservationRepository;
import com.startup.social.repository.VenueRepository;

import static org.mockito.Mockito.mock;

/** Birim testleri için: modülü Spring olmadan kurar. */
public final class EventWiring {

    private EventWiring() {
    }

    public static Events events(EventRepository events) {
        return new EventService(events, mock(VenueRepository.class), mock(CompanyRepository.class),
                mock(CompanyMembershipRepository.class), mock(ReservationRepository.class));
    }
}
