# Testler ve güvenlik kontrolleri

Beş katman var. Hepsi GitHub'da her push'ta kendiliğinden çalışır; yerelde de tek komutla çalıştırılabilir.

| Katman | Ne kontrol eder | Yerelde | Veritabanı |
|---|---|---|---|
| 1. Birim testleri | Tek tek kurallar: durak seçimi, 25 İzmir rotası, Web Push şifrelemesi, JWT | `.\scripts\maven.ps1 test` | Gerekmez |
| 2. Entegrasyon + güvenlik | Gerçek uygulamaya saldırı senaryoları (aşağıda) | `.\scripts\test-integration.ps1` | `social_db_it`, ayrı, her seferinde sıfırdan |
| 3. Uçtan uca (Playwright) | Gerçek tarayıcıda kullanıcı gibi tıklar | `.\scripts\test-e2e.ps1` (`-Headed` ile izlenir) | `social_db_e2e`, ayrı |
| 3b. Ekran senaryoları (`e2e/screens`) | Yolculuk ekranı; sunucu, harita, canlı bağlantı ve saat sahte | `cd e2e; npx playwright test -c screens` | Gerekmez |
| 4. Güvenlik taramaları | Sızmış sır, açıklı kütüphane, tehlikeli kod kalıbı | Yalnızca GitHub'da | — |

**Gerçek `social_db` veritabanına hiçbir test dokunmaz.** Testlerde Google, push ve SMS gibi dış servisler kapalıdır. Bu yüzden ücret çıkmaz, kota harcanmaz ve sonuç her seferinde aynıdır. Uygulama bu servisler yokken yerel yedek hesaplara düşer.

## API sözleşmesi

`ApiContractIT`, sunucunun verdiği API ile `docs/openapi.json` dosyasını karşılaştırır. Değişiklik isteyerek yapıldıysa `target/openapi.json` dosyasını (CI'da "openapi" dosyası) `docs/openapi.json` yerine koy. Alan silmeden önce yenisini ekle: telefonlardaki eski sürümler bir süre daha çalışır.

## Testlerin kendisi sınanıyor mu

Yeşil test, yalnızca kırmızı olabildiği gösterildiyse bir şey söyler. `.github/workflows/mutation.yml` haftada bir (ve elle) kodu bilerek bozar:

| Ne bozulur | Nasıl | Yerelde |
|---|---|---|
| Durak, ev alanı, yoldan ayrılma hesapları | pitest yüzlerce küçük hata koyar | `mvn test-compile org.pitest:pitest-maven:mutationCoverage -Pmutation` |
| Para, gizlilik ve yetki kuralları | `scripts/break-server.mjs` listesi | veritabanı ister, GitHub'da çalıştır |
| Ekranlar | `e2e/screens/break.mjs` listesi | `cd e2e; node screens/break.mjs` |

Hedef bir puan değil. Kaçan her hatayı oku: gerçekten bir şey bozuyorsa test ekle, bozmuyorsa (tam sınır değeri gibi) geç.

## Bir test nasıl hata yakalar

Test, "şu girdiyi verirsem şu sonucu bekliyorum" diye yazılır. Gerçek sonuç beklenenden farklıysa test kırmızı olur ve neyin tutmadığını yazar. Örnek:

```
başkasının talebini iptal engellenmeli ama durum 200
```

Bu mesaj, A kullanıcısının B'nin yolculuğunu iptal edebildiği (yani bir açık olduğu) anlamına gelir. Her bulunan hata bir teste dönüştürülür; aynı hata bir daha sessizce geri gelemez.

## 2. Entegrasyon + güvenlik testleri (`src/test/java/.../it/`)

Uygulama gerçek bir portta açılır, istekler gerçek HTTP ile atılır. Güvenlik filtreleri, CORS ve başlıklar dahil.

**`AuthenticationSecurityIT`: kimlik ve oturum**
- Girişsiz istekler 13 korumalı uçta 401 alır.
- Şu token'lar reddedilir:
  - Başka anahtarla imzalanmış token.
  - Eski, herkesin bildiği varsayılan anahtarla imzalanmış token.
  - `alg: none` (imzasız) token.
  - Gövdesi değiştirilmiş token.
  - Var olmayan kullanıcının token'ı.
- Kayıtta koşul onayı zorunlu; `role=ADMIN` gönderilerek yetki alınamaz.
- Profil yanıtında parola ya da parola özeti yok.
- Aynı hesaba 10 yanlış denemeden sonra giriş kilitlenir (429); kilitliyken doğru parola da beklemek zorunda.
- "Yanlış parola" ile "böyle bir hesap yok" aynı yanıtı verir; hesabın var olup olmadığı anlaşılmaz.
- Hata yanıtlarında Java yığın izi ya da iç bilgi yok.
- Güvenlik başlıkları mevcut: `nosniff`, `DENY`, CSP, `no-store`.
- Yabancı sitelere CORS izni verilmez.

**`AccessControlIT`: yetki (IDOR, en sık görülen açık türü)**
- Yolculukta yer almayan biri, başkasının yolculuğunda şunları **yapamaz**: iptal, biniş onayı, PIN girme, bekleme başlatma, "gelmedi" işaretleme, paylaşım linki oluşturma, puanlama, şikâyet.
- Yolcu kendi talebini onaylayamaz; PIN'i yalnızca sürücü girer.
- Sürücüye giden hiçbir yanıtta yolcunun PIN'i yok.
- PIN 5 yanlış denemede kilitlenir (10.000 olasılık kaba kuvvetle denenemez).
- Rezervasyon, acil durum kişisi ve "verimi indir" yalnızca sahibine görünür.
- Admin olmayan biri admin işlemlerine erişemez: şikâyet yönetimi, etkinlik/mekân oluşturma, sürücü onayı.
- Profil güncellemesiyle rol ya da puan yazılamaz.
- Girişsiz izleme sayfası e-posta ya da telefon göstermez, yalnızca sürücünün ilk adını gösterir; link tahmin edilemez uzunlukta.

**`TransportIT`: ulaşımın sözleşmesi**
- Rota aç, sefer başlat, eşleş, iste, onayla, bin, bitir. Yalnızca HTTP kullanır; içerideki kod yeniden yazılsa da değişmez.

**`EventIT`**: etkinlik, rezervasyon ve planların sözleşmesi, aynı yöntemle.

**`ModuleBoundaryTest`** (birim): bir modül başka bir modülün içini kullanırsa kırılır.

**`frontend/src/architecture.test.ts`** (vitest): aynı sınırlar ön yüzde. Bir özellik diğerini yalnız kapısından (`index.ts`) kullanır, döngü yoktur, Google kodu yalnız `features/map` içindedir, dosya 400 satırı geçmez, `README.md` sayfasındaki "Needs" satırı gerçek kodla aynıdır.

**`ConcurrencyIT`: aynı anda gelen istekler**
- Son koltuk ve etkinliğin son yeri iki kişiye verilmez.
- 24 yanlış PIN aynı anda gelse de yalnızca 5'i değerlendirilir.
- Yolculuk iki kez tamamlanmaz, puan kaybolmaz, aynı puan iki kez harcanmaz.

**`MigrationIT`**: içi dolu eski bir veritabanı güncellenince veri yerinde kalır.
**`DemoDataIT`**: demo verisi kurulur ve ikinci açılışta çoğalmaz.

**`PaymentWebhookIT`: ödeme bildirimi**
- İmzasız ya da yanlış imzalı bildirim reddedilir.
- Aynı bildirim 7 kez gelse de (6'sı aynı anda) tek dönem abonelik verilir.
- Tutar eksik ya da yanlışsa ödeme kabul edilmez.
- Abonelik süresi ödeme gelince başlar; erken yenileyen kalan gününü kaybetmez.
- İptalden sonra gelen ödeme, bırakılan yeri geri açmaz.
- Gönderilemeyen iade "bekliyor" görünür, "yapıldı" görünmez.

Yeni bir uç nokta eklenince: girişsiz 401 listesine ve gerekiyorsa `AccessControlIT`'e bir satır ekle.

## 3. Uçtan uca testler (`e2e/`)

`e2e/playwright.config.ts`, test backend'ini (port 8091) ve ön yüzü (port 5174) kendisi açıp kapatır. Senin 8080/5173 geliştirme ortamınla çakışmaz.

- **`auth.spec.ts`**:
  - Yanlış parola hata gösterir.
  - Giriş profile götürür; çıkıştan sonra korumalı sayfa açılmaz.
  - Kayıt butonu koşullar onaylanmadan pasif kalır.
  - Davet linki kodu doldurur.
  - Yasal metinler açılır ve "TASLAK" yazar.
- **`ride-safety.spec.ts`**:
  - Yolcu yolculuğu paylaşır; link girişsiz ayrı bir tarayıcıda açılır ve e-posta/telefon göstermez.
  - Geçersiz link reddedilir.
  - Acil durum butonu kısa dokunuşta tetiklenmez.
  - Sürücü yanlış PIN ile binişi onaylayamaz.

Bir test kırılırsa o anın ekran görüntüsü, videosu ve adım adım izi saklanır: `cd e2e; npx playwright show-report`. GitHub'da bunlar "playwright-report" olarak indirilir.

Yeni senaryo: `e2e/tests/` altına `xxx.spec.ts` ekle. Demo hesaplar `tests/helpers.ts` dosyasında.

## 4. Güvenlik taramaları (`.github/workflows/security.yml`)

Her push'ta ve her pazartesi 09:00'da çalışır.

- **Gitleaks**: tüm git geçmişinde sızmış parola ve API anahtarı arar.
  - Bilinçli istisnalar `.gitleaks.toml` dosyasında: test anahtarları ve artık reddedilen eski varsayılan JWT anahtarı.
  - **İlk çalıştırmada eski bir Google anahtarı bulursa:** o anahtar geçmişte açığa çıkmıştır. Yenile (bkz. `docs/google-api-guvenlik.md`).
- **OSV-Scanner**: `pom.xml` ve `package-lock.json` dosyalarındaki kütüphanelerde bilinen açıkları Google'ın açık veritabanında arar.
- **Semgrep**: kodda SQL/komut enjeksiyonu, XSS, zayıf kripto, sabit yazılmış sır gibi kalıpları arar. Yalnızca yüksek önem derecesindeki bulgular kırmızıya çevirir.
- **npm audit**: ön yüze giren paketlerde yüksek ve kritik açıkları arar.
- **Dependabot** (`.github/dependabot.yml`): kütüphane güncellemelerini (güvenlik yamaları dahil) haftalık pull request olarak açar. Her PR'ı CI test eder.

## GitHub'da nerede görünür

- Repo → **Actions** sekmesi: her çalışmanın sonucu.
- Commit'in yanında yeşil tik ya da kırmızı çarpı.
- Kırmızıya tıklayınca hangi test, hangi satır, neden kırıldı görünür.
- **Pull request'leri birleştirmeyi kırmızıyken engellemek için:** Settings → Branches → `main` için kural → "Require status checks to pass" → CI işlerini seç.

## Bilinen sınırlar

- Testler yalnızca yazılmış senaryoları yakalar. Yeni bir özellik ya da bulunan her hata yeni bir testle gelmeli.
- Uçtan uca testler demo verisine dayanır. Demo verisi (`demo` paketi) değişirse `e2e/tests/helpers.ts` ve `ApiIT` sabitleri güncellenmeli.
- Kod denetleyicisi (`npm run lint`) ve tip kontrolü (`tsc`) CI'yı kırar. Uyarıyı kapatan yorum ekleme, kodu düzelt.
