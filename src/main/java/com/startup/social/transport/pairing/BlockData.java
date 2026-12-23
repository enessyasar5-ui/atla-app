package com.startup.social.transport.pairing;

import com.startup.social.account.PersonalData;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
class BlockData implements PersonalData {

    private final UserBlockRepository blocks;

    BlockData(UserBlockRepository blocks) {
        this.blocks = blocks;
    }

    @Override
    public String name() {
        return "blocks";
    }

    /** Yalnızca kişinin kendi engelleri ve tarihleri: karşı tarafın adı ya da onu kimin engellediği yazılmaz. */
    @Override
    public Object export(Long userId) {
        return blocks.findAllByBlocker_IdOrderByCreatedAtDescIdDesc(userId).stream()
                .map(block -> Map.of("createdAt", block.getCreatedAt()))
                .toList();
    }

    @Override
    public void forget(Long userId) {
        blocks.deleteAll(blocks.findAllByBlocker_IdOrBlocked_Id(userId, userId));
    }
}
