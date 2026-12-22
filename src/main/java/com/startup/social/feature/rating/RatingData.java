package com.startup.social.feature.rating;

import com.startup.social.account.PersonalData;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

@Component
class RatingData implements PersonalData {

    private final TripRatingRepository ratings;

    RatingData(TripRatingRepository ratings) {
        this.ratings = ratings;
    }

    @Override
    public String name() {
        return "ratingsGiven";
    }

    @Override
    public Object export(Long userId) {
        return ratings.findAllByRater_Id(userId).stream()
                .map(rating -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("createdAt", rating.getCreatedAt());
                    row.put("score", rating.getScore());
                    row.put("tags", rating.getTags());
                    row.put("comment", rating.getComment());
                    return row;
                })
                .toList();
    }

    @Override
    public void forget(Long userId) {
        ratings.findAllByRater_Id(userId).forEach(rating -> rating.setComment(null));
    }
}
