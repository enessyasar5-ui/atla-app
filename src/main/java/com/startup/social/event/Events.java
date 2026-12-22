package com.startup.social.event;

import com.startup.social.dto.EventCreateRequestDTO;
import com.startup.social.dto.EventResponseDTO;
import com.startup.social.entity.ContextType;
import com.startup.social.entity.Event;
import com.startup.social.entity.User;

import java.util.List;

/** Etkinlikler ve paketleri. events, event_packages ve event_stages tablolarının sahibi. */
public interface Events {

    List<EventResponseDTO> list(ContextType context, User user);

    /** Şirket etkinliğini yalnızca o şirketin üyesi görür. */
    EventResponseDTO get(Long id, User user);

    /** Yönetici. */
    EventResponseDTO create(EventCreateRequestDTO request, User creator);

    /** Başka modüller için: etkinliğin kendisi, yoksa 404. */
    Event find(Long id);
}
