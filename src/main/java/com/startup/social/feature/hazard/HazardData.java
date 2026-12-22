package com.startup.social.feature.hazard;

import com.startup.social.account.PersonalData;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

@Component
class HazardData implements PersonalData {

    private final StopHazardReportRepository reports;

    HazardData(StopHazardReportRepository reports) {
        this.reports = reports;
    }

    @Override
    public String name() {
        return "hazardReports";
    }

    @Override
    public Object export(Long userId) {
        return reports.findAllByReporter_Id(userId).stream()
                .map(report -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("createdAt", report.getCreatedAt());
                    row.put("latitude", report.getLatitude());
                    row.put("longitude", report.getLongitude());
                    row.put("note", report.getNote());
                    row.put("status", report.getStatus().name());
                    return row;
                })
                .toList();
    }

    @Override
    public void forget(Long userId) {
        // Tehlikeli yer bilgisi başkalarını korur; yalnızca kişinin yazdığı not silinir.
        reports.findAllByReporter_Id(userId).forEach(report -> report.setNote(null));
    }
}
