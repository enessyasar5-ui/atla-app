package com.startup.social.dto;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
public class EventCreateRequestDTO {
    @jakarta.validation.constraints.NotBlank(message = "Baslik zorunludur")
    private String title;
    private String description;
    @jakarta.validation.constraints.NotNull(message = "Tarih zorunludur")
    private LocalDateTime eventDate;
    @jakarta.validation.constraints.Min(value = 1, message = "Kapasite en az 1 olmali")
    private int capacity;
    @jakarta.validation.constraints.NotNull(message = "Tutar zorunludur")
    @jakarta.validation.constraints.PositiveOrZero(message = "Tutar negatif olamaz")
    private BigDecimal prepaidAmount;
    private Long venueId;
    private Long companyId;
    private String context;
    private String visibility;
    private String paymentMode;
}
