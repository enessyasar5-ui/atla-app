package com.startup.social.transport.objection;

import com.startup.social.entity.User;

import java.time.LocalDateTime;
import java.util.List;

/**
 * "Hata olduğunu düşünüyor musunuz?": yasak denen bir yer için yolcunun itirazı.
 * İtiraz yeri kendiliğinden açmaz; yalnızca yöneticinin onayladığı yer açılır. stop_objections tablosunun sahibi.
 */
public interface StopObjections {

    record ObjectionView(Long id, double latitude, double longitude, String reason, String note, String status,
                         LocalDateTime createdAt) {
    }

    ObjectionView object(User user, Double latitude, Double longitude, String reason, String note);

    List<ObjectionView> open();

    ObjectionView review(Long id, String status);

    /** Bu noktanın yakınında onaylanmış bir itiraz var mı? */
    boolean approvedNear(double latitude, double longitude);
}
