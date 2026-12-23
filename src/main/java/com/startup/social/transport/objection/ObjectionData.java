package com.startup.social.transport.objection;

import com.startup.social.account.PersonalData;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

@Component
class ObjectionData implements PersonalData {

    private final StopObjectionRepository objections;

    ObjectionData(StopObjectionRepository objections) {
        this.objections = objections;
    }

    @Override
    public String name() {
        return "stopObjections";
    }

    @Override
    public Object export(Long userId) {
        return objections.findAllByUser_Id(userId).stream()
                .map(objection -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("createdAt", objection.getCreatedAt());
                    row.put("latitude", objection.getLatitude());
                    row.put("longitude", objection.getLongitude());
                    row.put("reason", objection.getReason() == null ? null : objection.getReason().name());
                    row.put("note", objection.getNote());
                    row.put("status", objection.getStatus().name());
                    return row;
                })
                .toList();
    }

    /** Yöneticinin açtığı yer başkalarına da açıktır, o kalır; kişinin yazdığı not ve diğer yerler silinir. */
    @Override
    public void forget(Long userId) {
        for (StopObjection objection : objections.findAllByUser_Id(userId)) {
            if (objection.getStatus() == StopObjection.Status.APPROVED) {
                objection.setNote(null);
            } else {
                objections.delete(objection);
            }
        }
    }
}
