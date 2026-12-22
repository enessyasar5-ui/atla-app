package com.startup.social.event;

import com.startup.social.dto.VenueCreateRequestDTO;
import com.startup.social.dto.VenueResponseDTO;
import com.startup.social.entity.Venue;

import java.util.List;

/** Mekânlar. venues tablosunun sahibi. */
public interface Venues {

    List<VenueResponseDTO> list();

    VenueResponseDTO get(Long id);

    /** Yönetici. */
    VenueResponseDTO create(VenueCreateRequestDTO request);

    /** Başka modüller için: mekânın kendisi, yoksa 404. */
    Venue find(Long id);
}
