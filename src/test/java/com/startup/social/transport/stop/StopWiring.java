package com.startup.social.transport.stop;

import com.startup.social.repository.StopSuggestionRepository;
import com.startup.social.repository.VirtualStopRepository;
import com.startup.social.transport.shared.People;

/** Birim testleri için: modülü Spring olmadan kurar. */
public final class StopWiring {

    private StopWiring() {
    }

    public static Stops stops(VirtualStopRepository stops, StopSuggestionRepository suggestions, People people) {
        return new StopService(stops, suggestions, people);
    }
}
