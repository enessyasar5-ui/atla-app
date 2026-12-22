package com.startup.social.dto;

import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class DriverCommuteLocationRequestDTO {
    @Size(max = 255)
    private String homeAddress;
    @Size(max = 255)
    private String homePlaceId;
    private Double homeLatitude;
    private Double homeLongitude;
    @Size(max = 255)
    private String workAddress;
    @Size(max = 255)
    private String workPlaceId;
    private Double workLatitude;
    private Double workLongitude;
}
