# Atla! — Ek özellikler (aç / kapat / sil rehberi)

Her özellik **tek bir ayarla kapatılabilir** ve kendi klasöründe durur, böylece gerekirse tamamen silinebilir.

- **Kapatmak:** `.env` ya da ortam değişkeniyle `APP_FEATURES_<AD>=false`. Örnek: `APP_FEATURES_CHAT=false`. Spring karşılığı: `app.features.<ad>=false`.
  - Listede olmayan özellik **açık** sayılır.
  - Ön yüz bayrakları `GET /api/features` ile öğrenir (`frontend/src/lib/features.ts` → `useFeature('<ad>')`).
  - Kapalı bir özelliğin uç noktası `404 FEATURE_DISABLED` döner; ön yüzdeki bileşeni hiç görünmez.
- **Silmek:** Aşağıda her özellik için "Silmek için" maddesi var: hangi klasörler silinecek, hangi bağlantı satırları kaldırılacak, hangi tablolar düşürülebilir.
  - Tablolar için `src/main/resources/db/migration` altına `DROP TABLE` içeren yeni bir `V<numara>__<ne>.sql` eklenir. Var olan dosya değiştirilmez.

Ortak altyapı: `config/FeatureFlags.java`, `controller/FeatureController.java`, `frontend/src/lib/features.ts`.

---

## trip-rating — Puanlama ve şikâyet
- **Ne yapar:**
  - Yolculuktan sonra iki taraf birbirini 1–5 yıldız ve etiketlerle puanlar. Yalnızca biniş onaylı ya da tamamlanmış yolculukta, 7 gün içinde, her taraf bir kez.
  - Profilde gerçek ortalama görünür.
  - "Sorun bildir": kategorili şikâyet.
  - **Otomatik inceleme:** En az 5 puanı olup ortalaması 3.5'in altına düşen ya da 3 açık şikâyeti olan sürücü `PENDING_REVIEW` olur ve eşleşmeden çıkar.
- **Uçlar:**
  - `POST /api/ratings`
  - `GET /api/ratings/pending`
  - `GET /api/ratings/users/{id}`
  - `POST /api/reports`
  - Admin: `GET /api/admin/reports`, `PATCH /api/admin/reports/{id}`
- **Tablolar:** `trip_ratings`, `user_reports`
- **Dosyalar:** `feature/rating/*`, `frontend/src/features/trip-rating/*`. Bağlantı noktaları: `transport-page.tsx` (`<RatingPrompt/>`), `profile-page.tsx` (`useMyRating`).
- **Silmek için:** İki klasörü sil, bu iki bağlantıyı kaldır. Profildeki puan satırını eski hâline döndür.
- **Ayarlanabilir:** `RatingService` içindeki sabitler: `REVIEW_THRESHOLD`, `REVIEW_MIN_RATINGS`, `REVIEW_OPEN_REPORTS`.

## boarding-pin — Biniş PIN'i
- **Ne yapar:**
  - Talep onaylanınca 4 haneli PIN üretilir. Yalnızca yolcu görür, sürücü girer.
  - 5 yanlış denemede kilitlenir.
  - Özellik açıkken yolcu kendi başına "bindim" diyemez.
- **Uç:** `POST /api/routes/requests/{id}/boarding-pin` `{pin}`
- **Alanlar:** `ride_requests.boarding_pin`, `boarding_pin_attempts`
- **Dosyalar:** `frontend/src/features/boarding-pin/*`. Ayrıca `RideRequestService` (`boardWithPin`, `newBoardingPin`, `toRideRequestResponse(…, viewer)`).
- **Kapatınca:** Eski "Araca bindim" butonu geri gelir.

## trip-safety — Yolculuğu paylaş + acil durum
- **Paylaş:**
  - `/izle/<token>` linki: tahmin edilemez, 6 saat geçerli.
  - Girişsiz izleme sayfası: sürücünün ilk adı, araç, plaka ve son konum.
  - Yolculuk bitince kapanır. 7 günden eski linkler gece silinir (privacy).
- **Acil durum:**
  - 3 saniye basılı tutunca `tel:112` açılır.
  - SMS sağlayıcısı bağlanınca acil durum kişisine izleme linki ve plaka gider. **Bugün SMS gitmiyor**, ekranda da böyle yazar.
- **SMS:** `feature/safety/SmsSender.java` arayüzü. Varsayılanı SMS göndermez, log'a yalnızca "gönderilmedi" yazar (mesaj içeriği yazılmaz). Gerçek SMS için Netgsm, İleti Merkezi vb. bir sağlayıcıyla bu arayüzü uygulayan bir `@Component` ekle.
- **Canlı konum:** `transport/live` yalnızca **bellekte** tutulur, veritabanına yazılmaz.
- **Uçlar:**
  - `POST /api/safety/share-links`
  - `GET /api/public/trip-share/{token}` (kimliksiz)
  - `POST /api/safety/emergency`
  - `GET` ve `PUT /api/safety/emergency-contact`
- **Tablo:** `trip_share_links`. Alanlar: `users.emergency_contact_name`, `users.emergency_contact_phone`.
- **Ayar:** `APP_PUBLIC_BASE_URL` (linklerin alan adı).

## push — Web Push bildirimleri, "sürücün yaklaşıyor"
- **Bildirimler:**
  - Yeni talep (sürücüye).
  - Kabul / ret / sürücü iptali (yolcuya).
  - Sürücü biniş noktasına 700 m'den fazla yaklaşınca (yolcuya).
  - Sürücü durakta beklemeye başlayınca (yolcuya).
- **Teknik:**
  - Şifreleme (RFC 8291) ve VAPID imzası (RFC 8292) yalnızca JDK ile yazıldı; dış kütüphane yok. Test: `WebPushCryptoTest`.
  - Service worker: `frontend/public/sw.js`.
  - Ön yüz: `frontend/src/features/push/push.ts`. Profildeki "Bildirimler" düğmesi izin ister ve abone yapar.
- **Anahtarlar:**
  - `python scripts/generate-vapid-keys.py` → `APP_PUSH_VAPID_PUBLIC_KEY`, `APP_PUSH_VAPID_PRIVATE_KEY`.
  - **Yayından sonra değiştirme**: değişirse herkes yeniden abone olmak zorunda kalır.
  - Anahtar yoksa bildirimler sessizce kapalıdır.
- **Tablo:** `push_subscriptions`
- **Dosyalar:** `feature/push/*`. Bağlantılar: `transport/live/LiveTripService`, `RideRequestService.push(...)`.

## no-show — "Gelmedi" kuralı
- **Akış:**
  - Sürücü "Bekle"ye basınca sunucu saati kaydedilir (`POST /api/routes/requests/{id}/wait`).
  - 3 dakika dolmadan "Gelmedi" kabul edilmez (`POST …/no-show`).
- **Sonuç:** Talep iptal olur ve yolcunun `no_show_count` değeri artar.
- **Alanlar:** `ride_requests.no_show`, `driver_wait_started_at`, `users.no_show_count`

## own-stop — Yolcu kendi durağını seçer
- **Ne yapar:** Yolcu eşleşme kartında "Tam işaretlediğim yerde bineyim" der, sunucu o noktayı denetler.
  - **Uygun:** talep o noktayla gider.
  - **Belirsiz** (türü bilinmeyen yol, Altınyol): uyarı gösterilir, yolcu onaylarsa gider.
  - **Yasak** (otoyol, rampa, köprü, tünel, kavşak, diğer hızlı yollar): gitmez, nedeni yazılır.
- **Sürücü** talepte "Durağı yolcu kendisi seçti" yazısını görür ve reddedebilir.
- **"Hata olduğunu düşünüyor musunuz?"** itirazı bize gönderir. Yer kendiliğinden açılmaz; yönetici onaylarsa 30 m çevresi, yalnızca kendi durağını seçenlere açılır. Kişi başı günde 5 itiraz.
- **Uygulamanın kendi seçimi değişmez:** belirsiz yolda yalnızca ESHOT durağını seçer.
- **Uç:** `POST /api/routes/{id}/own-stop`, `POST /api/stop-objections`. Yönetici: `GET /api/admin/stop-objections`, `PATCH /api/admin/stop-objections/{id}` (`APPROVED`, `REJECTED`)
- **Alan ve tablo:** `ride_requests.own_pickup`, `stop_objections` (V4)
- **Dosyalar:** `transport/road/OwnStop.java`, `transport/objection/*`, `MatchService.checkOwnStop`, `frontend/src/features/own-stop/*`
- **Eksik:** İniş noktası için bu seçenek yok.

## user-block — Bir daha eşleşmeyelim
- **Ne yapar:** Yolculuktan sonra "Sorun bildir → Bir daha eşleşmeyelim". İki taraf birbirini önerilerde, rota listesinde, etkinlik sürüşlerinde ve yolda bekleyenlerde görmez; bekleyen talep onaylanamaz.
- **Karşı tarafa söylenmez.** Talep göndermeye çalışırsa askıya alınmış sürücüyle aynı yanıtı alır.
- Yalnızca birlikte bir yolculuk talebi olan kişi engellenebilir. Geri almak: Profil → "Engellediğin kişiler".
- **Uçlar:** `GET /api/blocks`, `POST /api/blocks` `{rideRequestId}`, `DELETE /api/blocks/{id}`
- **Tablo:** `user_blocks` (V6)
- **Dosyalar:** `transport/pairing/*`, `frontend/src/features/user-block/*`
- **Eksik:** Onaylı yolculuğu kendiliğinden iptal etmez; ekranda böyle yazar.

## repeat-limit — Sürekli aynı ikili olmasın
- **Ne yapar:** Aynı yolcu ve sürücü 14 günde 3'ten fazla yolculuk tamamladıysa sürücü listenin sonuna düşer ve yolcuya "farklı sürücülerle de tanış" yazılır. 5'ten fazlaysa bir süre önerilmez.
- **Neden:** Sürekli aynı kişiler anlaşıp uygulamanın dışına çıkabilir.
- **Ayarlar:** `APP_PAIRING_DAYS`, `APP_PAIRING_OFTEN_AFTER`, `APP_PAIRING_STOP_AFTER`
- **Dosyalar:** `transport/pairing/PairingService`
- **Dikkat:** Gidiş ve dönüş iki yolculuk sayılır; her gün birlikte giden ikili sınıra üç günde ulaşır.

## night-rule — Gece kuralı
- **Ne yapar:** 22:00–06:00 arası (İstanbul saati) uygulama yalnızca otobüs durağı ya da ana cadde seçer, ara sokak seçmez. Yürüme sınırı %30 kısalır.
- **Yolcu ara sokağı kendisi seçerse** uyarı çıkar; onaylarsa gider (own-stop ile aynı yol).
- **Ayarlar:** `APP_NIGHT_FROM`, `APP_NIGHT_UNTIL`
- **Dosyalar:** `transport/road/NightRule.java`, `config/ClockConfig.java`
- **Eksik:** Sokağın aydınlık olup olmadığını bilmiyoruz.

## route-deviation — Sürücü yoldan ayrıldı
- **Ne yapar:** Araç planlanan yoldan 500 m'den fazla uzaklaşır ve en az bir dakika öyle kalırsa yolcular haber alır. Araçtaki yolcuya paylaşma ve 112 hatırlatılır, bekleyen yolcuya gecikme yazılır.
- **Nerede:** Uygulama açıkken yolculuk kartında; telefon bildirimi yalnızca push anahtarları ayarlıysa.
- **Yanlış alarm olmasın:** Sürücü önce yolda görülmüş olmalı; tek bir hatalı konum sayılmaz.
- **Dosyalar:** `transport/live/*`
- **Eksik:** Google anahtarı yokken yol düz çizgidir, uyarı çalışmaz. Gerçek trafikte henüz denenmedi.

## stop-hazards — "Burada araç durulmaz" bildirimi
- **Ne yapar:**
  - Onaylı sürücü bulunduğu konumu bildirir.
  - 30 m içinde 3 farklı sürücü bildirirse ya da admin onaylarsa nokta, rota üzerinde ±40 m'lik **kesin yasak** aralık olur.
- **Uçlar:** `POST /api/stop-hazards`. Admin: `GET /api/admin/stop-hazards`, `PATCH /api/admin/stop-hazards/{id}`.
- **Tablo:** `stop_hazard_reports`
- **Dosyalar:** `feature/hazard/*`, `frontend/src/features/stop-hazards/*`. Bağlantı: `MatchService` eşleşmede `hazards.rangesFor(...)`.

## reservation-cancel — Rezervasyon iptali
- **Kural:**
  - Etkinliğe `APP_RESERVATIONS_FREE_CANCEL_HOURS` (varsayılan 24) saatten fazla varken iptal: **tam iade**.
  - Daha az kaldıysa iade yok.
  - Her durumda yer geri açılır.
- **İade:** `payment/RefundGateway.java`. Varsayılanı para göndermez ve bunu söyler: yanıtta `pendingRefundAmount` dolar, ekranda "iaden bekliyor" yazar, log'a hata düşer. iyzico canlı anahtarları gelince iyzico Refund API ile uygulanır.
- **Uç:** `POST /api/reservations/{id}/cancel`
- **Ön yüz:** `frontend/src/features/reservation-cancel/*` (etkinlik sayfası)

## reservation-expiry — Ödenmeyen yer düşer
- **Kural:** Ücretli etkinlikte ayrılan yer `APP_RESERVATIONS_PAY_WITHIN_MINUTES` (varsayılan 30) dakika içinde ödenmezse açılır. Onaylı ve sponsorlu yerler etkilenmez.
- Süre dolduktan sonra gelen ödeme yeri geri açmaz; log'a "İADE GEREKLİ" düşer.
- **Dikkat:** Ödeme sağlayıcısı bağlanana kadar uygulamada ödeme düğmesi yok, bu yüzden ücretli etkinlikteki her yer 30 dakikada düşer.
- **Dosyalar:** `event/UnpaidReservations.java`

## event-rides — Etkinliğe birlikte git
- **Ne yapar:**
  - Etkinlik sayfasında o etkinliğe giden, yaklaşan ya da aktif sürüşler listelenir. Yalnızca onaylı sürücüler, ilk ad.
  - "Bu sürücüyle git", ulaşım ekranını hedef = mekân olarak açar ve arar. Güvenli durak kuralları aynen geçerli.
- **Uç:** `GET /api/events/{id}/rides`
- **Dosyalar:** `controller/EventRideController.java`, `RouteOffers.toEvent`, `frontend/src/features/event-rides/*`, `transport-page.tsx` (`?to=` okuyan effect).

## notices — Kişiye haber ve karar kaydı
- **Haber:** Yönetici karar verince ilgili kişinin profilinde görünür ve (açıksa) telefonuna bildirim gider. Metinler sabittir, serbest yazı gönderilemez. Şikâyet edilene haber verilmez.
- **Karar kaydı:** Hangi yönetici neye ne zaman karar verdi; yalnızca eklenir. Yönetim ekranının altında "Son kararlar".
- **Uç:** `GET /api/notices`, `POST /api/notices/read`, `GET /api/admin/decisions`
- **Tablo:** `user_notices`, `admin_decisions`, `driver_profiles.review_reason` (V5)
- **Dosyalar:** `notice/*`, `audit/*`, `frontend/src/features/notices/*`

## admin-page — Yönetim ekranı (`/yonetim`)
- **Ne yapar:** Bekleyen kararlar tek sayfada: sürücü başvuruları, şikâyetler, durak itirazları, "burada durulmaz" bildirimleri, şirketler ve davet kodları.
- **Kim görür:** yalnızca `ADMIN`. Asıl koruma sunucuda (`/api/admin/**`); ekran yalnızca gösterir. Kod diğer kullanıcılara indirilmez.
- **İlk yönetici:** veritabanında elle: `update users set role = 'ADMIN' where email = '...'`. Uygulamadan yönetici olunamaz.
- **Dosyalar:** `frontend/src/features/admin/*`

## company-invite — Davet koduyla şirkete katıl
- **Neden:** Şirket yolculuğu abonelik istemez. Bu yüzden üyelik kendiliğinden verilmez, yalnızca kodla kazanılır.
- **Ne yapar:**
  - Yönetici şirket açar ve kod üretir. Her kodun son günü ve kullanım sayısı var (varsayılan 14 gün, 20 kişi).
  - Çalışan kodu profilinde "Şirketine katıl" alanına yazar.
  - Kod iptal edilince yeni kimse giremez. Ayrılan kişi çıkarılınca şirket yolculukları hemen kapanır.
  - 10 yanlış denemeden sonra o kişi 15 dakika bekler. Geçersiz, dolmuş ve iptal edilmiş kod aynı yanıtı verir.
- **Uç:** `POST /api/company/join`. Yönetici: `POST /api/admin/companies`, `POST|GET /api/admin/companies/{id}/invites`, `DELETE /api/admin/company-invites/{id}`, `GET /api/admin/companies/{id}/members`, `DELETE /api/admin/companies/{id}/members/{userId}`
- **Tablo:** `company_invites` (V3)
- **Dosyalar:** `company/*`, `frontend/src/features/company-invite/*`
- **Eksik:** Test aşamasından sonra kurumsal e-posta ile doğrulama düşünülüyor.

## referral — Davet et, kazan
- **Ne yapar:**
  - Her kullanıcının 8 karakterlik davet kodu var. `/auth?davet=KOD` linki kayıt formunu kod dolu açar.
  - Davetli **ilk gerçek yolculuğunu** tamamlayınca (biniş onaylı) iki taraf da 50 Atla Puan kazanır.
  - Kayıtta değil yolculukta ödül verildiği için sahte hesapla puan toplamak zorlaşır.
- **Uç:** `GET /api/referrals/me`. Kayıtta `inviteCode` alanı.
- **Alanlar:** `users.invite_code`, `referred_by_id`, `referral_rewarded`, `bonus_points`
- **Dosyalar:** `feature/referral/*`, `frontend/src/features/referral/*`

## privacy — KVKK
- **Kayıt:**
  - Kullanım koşulları ve aydınlatma metni onayı **zorunlu**.
  - Konum işleme için ayrı açık rıza.
  - Sürüm ve tarih saklanır. Sürüm değişince mevcut kullanıcıdan uygulama içinde bir kez onay istenir (`TermsGate`).
- **Profil:** Konum rızası, "Verimi indir" (JSON), "Hesabımı sil".
  - Silme 30 gün sonra gerçekleşir: her modül kendi kişisel verisini siler (`account/PersonalData`), yolculuk ve ödeme kayıtları kimseye bağlanamadan kalır.
- **Gece temizliği (03:15):** Süresi dolan silmeler ve 7 günden eski izleme linkleri.
- **Metinler:** `frontend/public/legal/*.md` (**TASLAK — avukat onayı gerekli**). Sayfalar: `/yasal/aydinlatma`, `/yasal/kosullar`. Avukata sorular: `docs/legal/avukata-sorular.md`.
- **Uçlar:**
  - `GET /api/privacy`
  - `POST /api/privacy/accept-terms`
  - `PUT /api/privacy/location-consent`
  - `GET /api/privacy/export`
  - `POST` ve `DELETE /api/privacy/deletion`
- **Sürüm:** `privacy/PrivacyService` içindeki `LEGAL_VERSION`. Metin değişince artır; herkesten yeniden onay istenir.

## Bayraksız altyapı (kapatılmaz)
- **Güvenli biniş/iniş kuralları** (ESHOT durağı önceliği, otoyol/rampa/hızlı yol eleme): `docs/transport-stop-rules.md`. İzmir saha raporu: `docs/izmir-rota-raporu.md`.
- **Google API günlük sınırı:** `GoogleApiBudget`, `docs/google-api-guvenlik.md`.
- **Tarayıcı hata kaydı:** `/api/client-errors`, `frontend/src/lib/error-reporting.ts`.
- **Veritabanı yedeği:** `scripts/backup-db.ps1`.
- **Gerçek yürüme rotası ve sanal durak etiketi:** "Rotayı göster" ekranı (`WalkingDistanceService.walkingRoute`).
