# `onurtamer` dalı: değişiklik listesi

Bu dal `main` üzerine kurulu. Her başlık ayrı bir commit; istenmeyen bir başlık
`git revert <commit>` ile tek başına geri alınabilir. Sonraki commit'ler aynı dosyalara dokunduysa
revert sırasında küçük bir çakışma çıkabilir. O durumda en yeni commit'ten geriye doğru gitmek en kolayı.

Rota hesaplama (Google Routes ve yedek hesaplama), otoban/rampa kontrolü (`RoadClassifier`, `NoStopRange`),
yol eşleme (`RoadSnapService`), sanal durak eşleme (`RoutePolylineMatcher`) ve Google Places kodlarına
**dokunulmadı**.

---

## 1. Boş veritabanında açılış çökmesi (hata düzeltmesi)
**Commit:** Fix startup crash on an empty database

- **Sorun:** Veritabanı boşken uygulama ilk açılışta çöküyordu. Başlangıç verisi (seed) eklenirken
  etkinlik paketleri gibi sonradan yüklenen ilişkiler, açık bir veritabanı oturumu olmadan okunuyordu
  (`LazyInitializationException`).
- **Çözüm:** Başlangıç verisi tek bir işlem (transaction) içinde çalışıyor.
- **Etkisi:** Sadece açılış; davranış değişikliği yok.

## 2. Arayüz: tema ve animasyonlar
**Commit:** UI: corporate theme toggle and opt-out animations

- Kurumsal modda açık/koyu tema tercihi artık uygulanıyor (üst kabuk ve alt menü).
- Basma geri bildirimi, tema geçişi, sayfa geçişi ve kayan sekme göstergesi eklendi.
- `VITE_UI_ANIMATIONS=off` ile animasyonlar kapatılabiliyor.

## 3. Backend sağlamlaştırma (güvenlik)
**Commit:** Harden backend: authorization, validation, payments, transport

1. **Sürücü bildirim kanalı uyumsuzluğu (hata düzeltmesi).**
   - **Sorun:** Backend yolcu taleplerini `/topic/driver/{kullanıcı id}` kanalına gönderiyordu, uygulama ise
     `/topic/driver/{sürücü profili id}` kanalını dinliyordu. İki numara farklı olunca bildirim sürücüye ulaşmıyordu.
   - **Çözüm:** Artık iki taraf da sürücü profili numarasını kullanıyor.
   - Kurumsal modda bildirim sadece aynı şirketin sürücülerine gidiyor.
2. **WebSocket abonelik yetkisi.**
   - **Sorun:** Giriş yapmış herkes, herhangi bir yolculuğun canlı konum kanalına ve herhangi bir sürücünün
     talep kanalına abone olabiliyordu; yani başkasının konumunu izleyebiliyordu.
   - **Çözüm:** Konum kanalını sadece o yolculuğun sürücüsü ve o yolculukta bekleyen ya da onaylı talebi olan
     yolcu dinleyebiliyor. Sürücü kanalını sadece sürücünün kendisi dinleyebiliyor.
3. **Gerçek IP tespiti.** `X-Forwarded-For` başlığına sadece tanımlı proxy'lerden gelirse güveniliyor
   (`APP_TRUSTED_PROXIES`). Önceden herkes bu başlıkla sahte IP gönderip giriş sınırını atlatabiliyordu.
4. **Girdi doğrulama.** İstek DTO'larına doğrulama eklendi: zorunlu alanlar, uzunluk ve aralık. Hatalı istek
   400 ve alan bazlı mesajlarla dönüyor.
5. **Kapasite ve koltuk yarışı.** Etkinlik kapasitesi ve rota koltuk kontrolünde satır kilidi var. Aynı anda
   gelen iki istek son yeri iki kez alamıyor.
6. **Ödeme webhook'u.**
   - **Sorun:** `/api/payments/webhooks/**` herkese açıktı ve imza kontrolü yoktu. Herkes "ödendi" bildirimi
     gönderip rezervasyonunu ya da aboneliğini onaylatabiliyordu.
   - **Çözüm:** Artık HMAC imzası gerekiyor. `APP_PAYMENT_WEBHOOK_SECRET` boşsa uç kapalı (503).
   - Ödeme işleminin iç numarası (`conversationId`) kullanıcıya gösterilmiyor.
   - Not: Gerçek iyzico bağlanınca imza doğrulayıcı iyzico'nun kendi şemasıyla değiştirilmeli.
7. **Sürücü puanı kötüye kullanımı.**
   - Puan sadece yolcunun "Araca bindim" onayı verdiği yolculuklar için yazılıyor.
   - Yolcu başına puan en fazla 100 olabiliyor.
   - Askıya alınmış ya da reddedilmiş sürücüler yolcu alamıyor ve listelerde görünmüyor.
     **Not:** Test sürücüleri onaylı değilse ulaşım ekranı boş görünür. Sürücüyü onaylamak gerekir
     (`PATCH /api/drivers/applications/{id}/status`, ADMIN rolü).
8. **Giriş denemesi sınırı.** `main`'de sadece IP başına 10 denemelik bir sınır vardı ve IP doğrudan
   `X-Forwarded-For` başlığından okunduğu için başlığı değiştiren biri sınırı tamamen atlatabiliyordu.
   Bu adımda IP doğru okunuyor (3.3) ve hesap başına bir sayaç eklendi. Hesap başına sayaç yeni bir risk
   getirdi; 7. başlık onu düzeltiyor.

## 4. Kullanıcı uygulaması: biniş onayı
**Commit:** User app: boarding confirmation and type cleanup

- Yolcuya "Araca bindim" butonu eklendi; sürücü puanı bu onaya bağlı (3.7).
- Yolcu, sürücünün canlı konumunu sadece sunucunun bildirdiği yolculuk için dinliyor. Bu, 3.2'deki
  sunucu kuralıyla aynı.
- TypeScript hataları temizlendi; `npm run build` hatasız çalışıyor.

## 5. Docker ve nginx
**Commit:** Docker: configurable ports, backend on localhost only, safer proxy

- Portlar `.env`'den geliyor (`FRONTEND_PORT`, `BACKEND_PORT`).
- Backend sadece `127.0.0.1`'e açık; dışarıdan erişim nginx üzerinden.
- nginx, istemcinin gönderdiği `X-Forwarded-For` başlığını gerçek adresle eziyor; sahte IP taşınamıyor.
- **Hata düzeltmesi:** Backend yeniden başlayıp yeni bir IP alınca nginx eski IP'de takılı kalıyor ve 502
  veriyordu. Artık Docker DNS'i yeniden soruyor.

## 6. WebSocket mesaj gönderme yetkisi (güvenlik)
**Commit:** WebSocket: authorize SEND frames and require JWT on STOMP connect

- **Sorun:** Giriş yapmış biri `/topic/...` kanallarına doğrudan mesaj gönderebiliyordu. Örneğin bir sürücüye
  sahte "yeni yolcu talebi" gönderebiliyor ya da bir yolculuğa sahte sürücü konumu basabiliyordu.
  Ayrıca `STOMP` komutuyla bağlanınca (CONNECT yerine) token kontrolü atlanıyordu.
- **Çözüm:** İstemci sadece `/app/trip/{id}/location` adresine mesaj gönderebiliyor (sürücü konumu; sunucu
  zaten sürücü kontrolü yapıyor). `STOMP` komutu da token istiyor. Bilinmeyen komutlar atılıyor.

## 7. Giriş: kilit saldırganın IP'sine (güvenlik)
**Commit:** Login: limit the attacker's IP, not the victim's account

- **Sorun:** 3. adımda eklenen hesap başına sayaç yüzünden kurbanın e-postasıyla 10 yanlış şifre deneyen biri,
  kurbanı 15 dakika hesabından kilitleyebiliyordu; bu sürekli tekrarlanabilir. Ayrıca `main`'den kalma bir
  sorun da vardı: sayaçların süresi dolanlar hiç silinmiyordu, bu yüzden bellek sınırsız büyüyebiliyordu.
- **Çözüm:**
  - IP başına geniş sınır: 50 yanlış deneme / 15 dk (çok hesap deneme saldırısına karşı).
  - IP ve e-posta çifti başına dar sınır: 10 / 15 dk.
  - Hesap kilidi yok; kurban kendi IP'sinden hemen girebiliyor.
  - Başarılı giriş IP sayacını sıfırlamıyor. Böylece saldırgan arada kendi hesabına girerek sınırı atlatamıyor.
  - Sayaçlar en fazla 100 bin anahtar tutuyor ve süresi dolanlar dakikada bir siliniyor.
- **Ayarlar:** `APP_LOGIN_IP_MAX_FAILURES`, `APP_LOGIN_PAIR_MAX_FAILURES`, `APP_LOGIN_WINDOW_MINUTES`.

## 8. Açılışta demo temizliği çökmeleri (hata düzeltmesi)
**Commit:** Fix startup crashes in demo seed cleanup

Bunlar sadece `APP_SEED_TRANSPORT_DEMO_ENABLED=true` iken çalışan koddaydı:
- **Sorun 1:** Notu boş bir rota varsa açılış çöküyordu (`Set.of(...).contains(null)` NullPointerException
  fırlatıyor). Çözüm: not boşsa kontrol atlanıyor.
- **Sorun 2:** Temizlik kodu, gerçek bir rotanın ya da talebin kullandığı geçici durakları silmeye çalışıyordu.
  Veritabanı yabancı anahtar hatası verdiği için uygulama açılmıyordu. Çözüm: sadece hiçbir yerden
  kullanılmayan geçici duraklar siliniyor.

## 9. Etkinlik rotası ile normal rotanın birbirini ezmesi (hata düzeltmesi)
**Commit:** Routes: an event route no longer overwrites a normal route

- **Sorun:** Rota oluştururken sürücünün aynı duraklı son rotası yeniden kullanılıyordu. Biri etkinliğe bağlı,
  diğeri bağlı değilse biri diğerinin üzerine yazılıyordu.
- **Çözüm:** Yeniden kullanım sadece etkinlik bilgisi de aynıysa yapılıyor.

## 10. Hata kodları (güvenlik ve kararlılık)
**Commit:** Unified API errors

- **Sorun:**
  - Beklenmeyen her hata 403 "yetkisiz" olarak dönüyordu, çünkü Spring'in `/error` sayfası güvenlik
    ayarlarında kapalıydı. Hatalar teşhis edilemiyordu.
  - `IllegalArgumentException` her durumda 404, `IllegalStateException` her durumda 400 dönüyordu.
  - Bu şekilde çöken yerler: aynı e-postayla ikinci kayıt, aynı plakayla başka sürücünün başvurusu,
    boş gövdeli `PATCH /api/me/context`, adres çubuğunda geçersiz değer (`?context=XYZ`).
- **Çözüm:**
  - Kodlar: 400 geçersiz istek, 401 giriş yok, 403 yetki yok, 404 bulunamadı, 409 çakışma, 500 beklenmeyen hata.
  - Her hata aynı JSON biçiminde ve ön yüzün kullandığı bir `code` alanı içeriyor.
  - Aynı e-posta ya da plaka artık 409 dönüyor; boş ya da hatalı istekler 400.
  - Girişsiz istek artık 403 yerine 401 dönüyor.
- **Hata kimliği (traceId):**
  - 500'de kullanıcı sadece genel bir mesaj ve rastgele 8 karakterlik bir kimlik görüyor. Kimlik kullanıcı,
    istek ya da hata hakkında hiçbir bilgi taşımıyor.
  - Yanıtta SQL, iz kaydı, sınıf adı ya da yol yok; bunu test de kontrol ediyor.
  - Ayrıntı sadece sunucu logunda; sorgu dizesi, başlıklar ve gövde loglanmıyor.
  - Benzersizlik ihlallerinde ham SQL mesajı loga yazılmıyor, çünkü e-posta gibi kişisel veri içerebilir.
    Sadece kısıt adı yazılıyor.
- **Kurallar:** README'deki "Error handling (API)" bölümünde.

## 11. Güvenlik başlıkları ve CSP
**Commit:** Security headers with enforced CSP and violation logging

- **Sorun:** Sayfalar hiçbir güvenlik başlığı göndermiyordu. Site başka bir sitenin içine gömülüp kullanıcıya
  istemediği bir butona tıklatılabilirdi (clickjacking). Bir XSS açığına karşı ikinci savunma hattı yoktu.
  nginx sürüm numarasını gösteriyordu.
- **Çözüm:**
  - nginx sürümü gizlendi.
  - Başlıklar: CSP, `X-Frame-Options: DENY`, `nosniff`, `Referrer-Policy`, `Permissions-Policy`, `COOP`.
  - CSP sadece uygulamanın kendisine, picsum görsellerine ve Google Maps alan adlarına izin veriyor.
  - API yanıtları hiçbir şey yükleyemiyor.
  - `index.html` içindeki satır içi betik ayrı bir dosyaya taşındı.
- **CSP nedir:** Tarayıcıya "bu sayfada sadece şu adreslerden gelen kod çalışabilir" diyen kural listesi.
  Biri sayfaya kötü niyetli kod sokmayı başarsa bile tarayıcı onu çalıştırmaz.
- **İhlal kaydı:** Tarayıcı bir şeyi engellediğinde `POST /api/security/csp-report` adresine rapor gönderiyor;
  rapor `security.csp` adıyla loga yazılıyor. Rapor boyutu sınırlı, IP başına 30 rapor kaydediliyor ve
  adreslerin sorgu kısmı yazılmıyor.
- **HSTS:** HTTPS'e geçince `APP_HSTS_VALUE` ile açılıyor; boşsa gönderilmiyor.
- **Not:** Google Maps anahtarı eklendiğinde ulaşım ekranını bir kez açıp `security.csp` loguna bakılmalı.
  Google ek alan adı isterse `docker/security-headers-frontend.conf` dosyasına eklenir.

---

## Ek açıklama A: WebSocket'te arayüzde ne oluyordu?

WebSocket iki iş için kullanılıyor:
- **Canlı konum:** Sürücü "Yola çık" deyince telefonu ~4 saniyede bir konum gönderiyor; talebi olan yolcu
  haritada arabanın ilerlediğini görüyor (`/topic/trip/{yolculuk}/location`).
- **Yolcu bildirimi:** Yolcu "Burada bekliyorum" deyince yakındaki sürücünün telefonu titriyor ve
  "X durağında bekliyor" kartı açılıyor (`/topic/driver/{sürücü}/passenger-intents`). Bildirimde yolcunun adı
  ve beklediği yerin koordinatı var.

Aşağıdaki açıkların hiçbiri normal arayüzde bir butonla tetiklenmiyordu. Hepsi, hesap açmış birinin tarayıcı
konsolunda birkaç satır kod çalıştırmasıyla mümkündü. Sadece E maddesi normal kullanımda görünüyordu.

| | Önceden ne oluyordu | Şimdi |
|---|---|---|
| A | Kanal adındaki yolculuk numarasını değiştiren biri, o an yoldaki **herhangi bir sürücünün canlı konumunu** izleyebiliyordu. | Sadece o yolculuğun sürücüsü ve o yolculukta bekleyen ya da onaylı talebi olan yolcu dinleyebiliyor (başlık 3). |
| B | Sürücü numarasını değiştiren biri, başka sürücülere giden **yolcu adlarını ve bekleme noktalarını** görebiliyordu. | Kanalı sadece sahibi olan sürücü dinleyebiliyor (başlık 3). |
| C | Konum gönderme sunucuda sürücü kontrolünden geçiyordu, ama mesaj doğrudan `/topic/...` adresine yazılırsa kontrol atlanıyordu. Yolcunun haritasında araba başka bir yere ışınlanabiliyor, sürücüye olmayan bir yolcunun "bekliyorum" bildirimi düşürülebiliyordu. | İstemci sadece `/app/trip/{id}/location` adresine yazabiliyor; bu adres sürücü kontrolünden geçiyor (başlık 6). |
| D | `CONNECT` yerine `STOMP` komutuyla bağlanan biri token kontrolünü atlıyordu. | İki komut da token istiyor (başlık 6). |
| E | Yolcu "Burada bekliyorum" diyordu ama sürücünün telefonunda hiçbir şey olmuyordu; sunucu kullanıcı numarasına, uygulama sürücü profili numarasına bakıyordu. | İki taraf aynı numarayı kullanıyor (başlık 3). |

## Ek açıklama B: Tam olarak neler gizlendi?

1. **nginx sürümü:** `Server` başlığında ve hata sayfalarında tam sürüm (ör. `nginx/1.27.x`) yazıyordu;
   saldırgan o sürümün bilinen açıklarını arayabilirdi. Artık sadece `nginx` yazıyor (`server_tokens off`).
2. **Sunucu hata ayrıntıları:** Yanıtta tablo/sütun adı, SQL parçası, Java sınıf adı ya da iz kaydı yok.
   Kullanıcı sadece altı alan görüyor: zaman, durum, hata türü, `code`, genel mesaj, `traceId`.
   `traceId` rastgele; içinde kullanıcı, tarih, sunucu ya da veritabanı bilgisi yok. Tek işi logda ilgili
   satırı bulmak (başlık 10).
3. **Ödeme işleminin iç numarası** (`conversationId`) kullanıcıya dönmüyor; webhook taklidinde işe yarayabilecek
   bir bilgiydi (başlık 3).
4. **Log'a giden kişisel veri:** Ham SQL mesajı, sorgu dizesi, başlıklar, gövde ve CSP raporlarındaki
   `?token=...` gibi adres parametreleri loga yazılmıyor.
5. **Başka sitelere giden adres:** `Referrer-Policy` sayesinde sitemizden çıkan kullanıcının bulunduğu
   sayfanın tam adresi değil, sadece alan adımız karşı siteye gidiyor.

## Ek açıklama C: CSP ve diğer başlıklar neyi engelliyor?

CSP, sunucunun her sayfayla tarayıcıya gönderdiği bir izin listesi: "bu sitede şu adreslerden gelen kod,
görsel ve bağlantılar çalışabilir, gerisini engelle." Bir gün kullanıcı adına, etkinlik açıklamasına ya da
bozuk bir npm paketine zararlı kod sızsa bile tarayıcı onu çalıştırmaz; çalışsa da token'ı listede olmayan bir
sunucuya gönderemez. Yani hata yapsak bile hasarı durduran ikinci kilit.

| Ne | İzin verilen yer |
|---|---|
| Kod (script) | Site ve Google Maps |
| Görseller | Site, picsum, Google harita görselleri |
| Veri bağlantıları (API, WebSocket) | Site ve Google Maps |
| Yazı tipleri | Site ve Google Fonts |
| Başka sitenin içine gömülme | Hiçbir yer |
| Eski eklentiler (Flash vb.) | Hiçbiri |

Diğer başlıklar:
- `X-Frame-Options: DENY`: Site başka bir sitenin içine görünmez katman olarak gömülüp kullanıcıya fark
  ettirmeden butona bastırılamaz (clickjacking).
- `X-Content-Type-Options: nosniff`: "Resim" diye yüklenen bir dosya kod gibi çalıştırılamaz.
- `Permissions-Policy`: Konum sadece bizim siteye açık; kamera, mikrofon, ödeme ve USB tamamen kapalı.
- `Cross-Origin-Opener-Policy`: Sitemizi yeni sekmede açan başka bir site o sekmeye erişemez.

---

## Bilinen açık noktalar (bu dalda çözülmedi)
- **Araçla gelme indirimi:** `byCar=true` gönderen herkes ücretli etkinlikte %50 indirim alıyor; sunucu
  kontrol etmiyor.
- **CORS listesi çok geniş:** `*.netlify.app`, `*.vercel.app`, `*.onrender.com`. Ayrıca nginx `Origin`
  başlığını eziyor.
- **Kullanıcı tespiti:** Kayıt mesajı ve giriş süresi farkı, bir e-postanın kayıtlı olup olmadığını belli ediyor.
- **Sınırsız kayıt:** Kayıt sayısında sınır yok. Ödeme bekleyen rezervasyonlar kapasiteyi süresiz tutuyor.
- **Eski bağımlılıklar:** Bazı bağımlılıklarda bilinen açıklar var (`npm audit`); Spring Boot güncellenmeli.
- **Konum kaydı:** Seçilen sanal durak tarayıcı deposunda tutuluyor.
