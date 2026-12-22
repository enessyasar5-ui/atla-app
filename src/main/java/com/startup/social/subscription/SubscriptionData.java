package com.startup.social.subscription;

import com.startup.social.account.PersonalData;
import com.startup.social.repository.SubscriptionRepository;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

@Component
class SubscriptionData implements PersonalData {

    private final SubscriptionRepository subscriptions;

    SubscriptionData(SubscriptionRepository subscriptions) {
        this.subscriptions = subscriptions;
    }

    @Override
    public String name() {
        return "subscriptions";
    }

    @Override
    public Object export(Long userId) {
        return subscriptions.findAllByUser_Id(userId).stream()
                .map(subscription -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("plan", subscription.getPlan().getName());
                    row.put("status", subscription.getStatus());
                    row.put("startDate", subscription.getStartDate());
                    row.put("endDate", subscription.getEndDate());
                    return row;
                })
                .toList();
    }

    @Override
    public void forget(Long userId) {
        // Ödeme kaydı yasal süre boyunca saklanır; adı ve e-postası silinmiş hesaba bağlı kalır.
    }
}
