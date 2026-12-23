package com.startup.social.feature.hazard;

import com.startup.social.entity.User;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Sürücünün "burada araç durulamıyor" bildirimi (özellik: stop-hazards). 30 m içinde 3 farklı sürücü
 * bildirince ya da admin onaylayınca nokta yasak bölge olur; biniş/iniş oraya düşmez.
 */
@Entity
@Table(name = "stop_hazard_reports")
@Getter
@Setter
@NoArgsConstructor
class StopHazardReport {

    public enum Status { OPEN, CONFIRMED, REJECTED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "reporter_id")
    private User reporter;

    @Column(nullable = false)
    private Double latitude;

    @Column(nullable = false)
    private Double longitude;

    @Column(length = 300)
    private String note;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status = Status.OPEN;

    @Column(nullable = false)
    private LocalDateTime createdAt;
}
