package com.startup.social.demo;

import com.startup.social.entity.Company;
import com.startup.social.entity.ContextType;
import com.startup.social.entity.Event;
import com.startup.social.entity.EventPackage;
import com.startup.social.entity.EventPaymentMode;
import com.startup.social.entity.EventStage;
import com.startup.social.entity.EventType;
import com.startup.social.entity.EventVisibility;
import com.startup.social.entity.Venue;
import com.startup.social.repository.EventRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Demo etkinlikleri: başlığa göre kontrol eder, var olanı tekrar eklemez. */
@Component
@ConditionalOnProperty(name = "app.seed.demo-data.enabled", havingValue = "true")
class DemoEvents {

    private final EventRepository events;

    DemoEvents(EventRepository events) {
        this.events = events;
    }

    void ensure(Venue venue, Company company) {
        if (events.count() == 0) {
            addFirstEvents(venue, company);
        }
        addCompanyCatalog(venue, company);
    }

    private void addFirstEvents(Venue venue, Company company) {
        Event individualEvent = new Event();
        individualEvent.setTitle("After Office Networking");
        individualEvent.setDescription("Open networking night for employees and friends.");
        individualEvent.setEventDate(LocalDateTime.now().plusDays(5).withHour(19).withMinute(30));
        individualEvent.setCapacity(60);
        individualEvent.setPrepaidAmount(new BigDecimal("350.00"));
        individualEvent.setVenue(venue);
        individualEvent.setContext(ContextType.INDIVIDUAL);
        individualEvent.setVisibility(EventVisibility.PUBLIC);
        individualEvent.setPaymentMode(EventPaymentMode.USER_PAID);
        individualEvent.setType(EventType.NETWORKING);
        addPackage(individualEvent, "Standart", "Etkinlik girişi ve ikram.", "350.00", false, 0);
        addPackage(individualEvent, "Premium", "Öncelikli giriş, ikram ve ağırlama masası.", "500.00", true, 1);
        events.save(individualEvent);

        Event companyEvent = new Event();
        companyEvent.setTitle("Ornek Sirket Townhall");
        companyEvent.setDescription("Internal company townhall and networking session.");
        companyEvent.setEventDate(LocalDateTime.now().plusDays(2).withHour(18).withMinute(0));
        companyEvent.setCapacity(120);
        companyEvent.setPrepaidAmount(BigDecimal.ZERO);
        companyEvent.setCompany(company);
        companyEvent.setContext(ContextType.COMPANY);
        companyEvent.setVisibility(EventVisibility.COMPANY);
        companyEvent.setPaymentMode(EventPaymentMode.COMPANY_SPONSORED);
        companyEvent.setType(EventType.NETWORKING);
        events.save(companyEvent);
    }

    /** Şirket etkinlikleri: sponsorlu (ücretsiz), yalnızca o şirketin üyeleri görür. */
    private void addCompanyCatalog(Venue venue, Company company) {
        // Her kurumsal etkinliğin bir "akış planı" (aşamalar) var; tek mekânlı olanlarda chainLabel yok.
        addCompanyEvent(venue, company,
                "Yapay Zeka & Üretkenlik Semineri", EventType.SEMINAR,
                "Günlük işte yapay zeka araçlarıyla verimlilik: canlı demolar ve örnek senaryolar.",
                3, 14, 0, 80, null,
                new String[][]{
                        {"Kayıt & karşılama", "Konferans Salonu", "Yaka kartı ve hoş geldin ikramı.", "0", "20", null},
                        {"Sunum & canlı demo", "Konferans Salonu", "AI araçlarıyla iş akışı örnekleri.", "25", "80", null},
                        {"Soru-cevap & kapanış", "Konferans Salonu", "Katılımcı soruları ve özet.", "85", "110", null},
                });

        addCompanyEvent(venue, company,
                "Çeyrek Sonu Strateji Toplantısı", EventType.NETWORKING,
                "Departman hedefleri, sonuçlar ve gelecek çeyrek planı; ardından ekip networking'i.",
                6, 16, 30, 150, null,
                new String[][]{
                        {"Açılış & çeyrek sonuçları", "Ana Salon", "Yönetim açılışı ve KPI değerlendirmesi.", "0", "40", null},
                        {"Departman sunumları", "Ana Salon", "Her departmandan kısa ilerleme sunumu.", "45", "105", null},
                        {"Networking & ikram", "Fuaye", "Serbest sohbet ve atıştırmalık.", "110", "165", null},
                });

        addCompanyEvent(venue, company,
                "Liderlik Gelişim Atölyesi", EventType.WORKSHOP,
                "Takım liderleri için uygulamalı geri bildirim ve koçluk atölyesi (kontenjan sınırlı).",
                8, 10, 0, 30, null,
                new String[][]{
                        {"Isınma & hedef belirleme", "Eğitim Odası", "Beklentiler ve gün planı.", "0", "30", null},
                        {"Vaka çalışması", "Eğitim Odası", "Gruplarla liderlik senaryoları.", "35", "110", null},
                        {"Geri bildirim & koçluk", "Eğitim Odası", "Bireysel geri bildirim turu.", "115", "165", null},
                });

        addCompanyEvent(venue, company,
                "Departman Buluşması: Kahvaltı", EventType.CAFE,
                "Departmanlar arası tanışma kahvaltısı ve serbest sohbet.",
                2, 9, 0, 40, null,
                new String[][]{
                        {"Kahvaltı & tanışma", "Teras Kafe", "Açık büfe kahvaltı ve tanışma.", "0", "45", null},
                        {"Masa rotasyonu", "Teras Kafe", "Departmanlar arası kısa sohbet turları.", "50", "90", null},
                });

        addCompanyEvent(venue, company,
                "Yeni Başlayanlar Oryantasyonu", EventType.SEMINAR,
                "Yeni çalışanlar için şirket, sistemler ve ekip tanışma oturumu.",
                4, 10, 0, 25, null,
                new String[][]{
                        {"Karşılama & şirket tanıtımı", "Toplantı Odası A", "Vizyon, değerler ve organizasyon.", "0", "40", null},
                        {"Sistem & araç eğitimi", "Toplantı Odası A", "İç sistemler ve uygulama kullanımı.", "45", "105", null},
                        {"Ekip tanışması & ofis turu", "Ofis Katı", "Ekiplerle tanışma ve ofis gezisi.", "110", "160", "Kat geçişi"},
                });

        addCompanyEvent(venue, company,
                "Mühendislik Demo Günü", EventType.WORKSHOP,
                "Ekiplerin ürün ve POC demolarını paylaştığı teknik buluşma.",
                7, 13, 30, 60, null,
                new String[][]{
                        {"Lightning talks", "İnovasyon Lab", "5 dakikalık hızlı teknik sunumlar.", "0", "45", null},
                        {"Canlı demo oturumu", "İnovasyon Lab", "Ekiplerin ürün/POC demoları.", "50", "120", null},
                        {"Tartışma & retro", "İnovasyon Lab", "Öğrenimler ve sonraki adımlar.", "125", "165", null},
                });

        addCompanyEvent(venue, company,
                "Yıl Sonu Değerlendirme & Ödül Töreni", EventType.NETWORKING,
                "Yılın değerlendirmesi, ekip ödülleri ve kutlama gecesi.",
                10, 18, 0, 200, null,
                new String[][]{
                        {"Karşılama kokteyli", "Balo Salonu Fuaye", "Karşılama içeceği ve networking.", "0", "40", null},
                        {"Yıl değerlendirmesi", "Balo Salonu", "Yıl boyu başarıların sunumu.", "45", "90", null},
                        {"Ödül töreni", "Balo Salonu", "Yıl yıldızları ve takım ödülleri.", "95", "140", null},
                        {"Kapanış & kutlama", "Balo Salonu", "Serbest program ve kutlama.", "145", "220", null},
                });

        // Çok mekânlı zincir kurumsal etkinlik (chainLabel ile "Zincir" rozeti)
        addCompanyEvent(venue, company,
                "İnovasyon Günü", EventType.OTHER,
                "Gün boyu süren iç inovasyon etkinliği: açılış konuşması, paralel atölyeler ve kapanış kokteyli.",
                12, 9, 30, 100, "Açılış → Atölyeler → Kokteyl",
                new String[][]{
                        {"Açılış konuşması", "Ana Salon", "Vizyon paylaşımı ve günün akışı.", "0", "60", null},
                        {"Atölye oturumları", "Toplantı Katı", "Paralel ürün ve teknoloji atölyeleri.", "75", "240", "Kat geçişi"},
                        {"Kapanış kokteyli", "Teras", "Ödüller ve networking kokteyli.", "260", "360", null},
                });
    }

    private void addCompanyEvent(Venue venue, Company company, String title, EventType type, String description,
                                 int daysAhead, int hour, int minute, int capacity,
                                 String chainLabel, String[][] stages) {
        if (events.findAll().stream().anyMatch(event -> title.equals(event.getTitle()))) {
            return;
        }
        Event event = new Event();
        event.setTitle(title);
        event.setType(type);
        event.setDescription(description);
        event.setEventDate(LocalDateTime.now().plusDays(daysAhead).withHour(hour).withMinute(minute).withSecond(0).withNano(0));
        event.setCapacity(capacity);
        event.setPrepaidAmount(BigDecimal.ZERO);
        event.setVenue(venue);
        event.setCompany(company);
        event.setContext(ContextType.COMPANY);
        event.setVisibility(EventVisibility.COMPANY);
        event.setPaymentMode(EventPaymentMode.COMPANY_SPONSORED);
        event.setChainLabel(chainLabel);
        for (int i = 0; i < stages.length; i++) {
            String[] stage = stages[i];
            addStage(event, stage[0], stage[1], stage[2], stage[5],
                    Integer.parseInt(stage[3]), Integer.parseInt(stage[4]), i);
        }
        events.save(event);
    }

    private static void addStage(Event event, String title, String venue, String note, String transfer,
                                 int startOffsetMin, int endOffsetMin, int sortOrder) {
        EventStage stage = new EventStage();
        stage.setEvent(event);
        stage.setTitle(title);
        stage.setVenue(venue);
        stage.setNote(note);
        stage.setTransfer(transfer);
        stage.setStartTime(event.getEventDate().plusMinutes(startOffsetMin));
        stage.setEndTime(endOffsetMin >= 0 ? event.getEventDate().plusMinutes(endOffsetMin) : null);
        stage.setSortOrder(sortOrder);
        event.getStages().add(stage);
    }

    private static void addPackage(Event event, String name, String description,
                                   String price, boolean recommended, int sortOrder) {
        EventPackage pkg = new EventPackage();
        pkg.setEvent(event);
        pkg.setName(name);
        pkg.setDescription(description);
        pkg.setPrice(new BigDecimal(price));
        pkg.setRecommended(recommended);
        pkg.setSortOrder(sortOrder);
        event.getPackages().add(pkg);
    }
}
