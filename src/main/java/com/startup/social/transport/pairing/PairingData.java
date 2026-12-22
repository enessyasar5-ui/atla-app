package com.startup.social.transport.pairing;

import com.startup.social.account.PersonalData;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
class PairingData implements PersonalData {

    private final UserBlockRepository blocks;

    PairingData(UserBlockRepository blocks) {
        this.blocks = blocks;
    }

    @Override
    public String name() {
        return "blockedPeople";
    }

    /** Yalnızca tarih: karşı tarafın adı onun kişisel verisidir. */
    @Override
    public Object export(Long userId) {
        return blocks.findAllByBlockerIdOrderByCreatedAtDesc(userId).stream()
                .map(block -> Map.of("since", block.getCreatedAt()))
                .toList();
    }

    @Override
    public void forget(Long userId) {
        blocks.deleteAllOf(userId);
    }
}
