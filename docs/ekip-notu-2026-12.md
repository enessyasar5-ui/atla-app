# Ekip notu — Aralık 2026 güncellemesi

Selam! `onurtamer` dalındaki çalışmanı `main`'e birleştirdim, üstüne epey şey ekledim. Bu not, ne değiştiğini ve senin tarafında neler yapman gerektiğini özetliyor. Teknik ayrıntılar ilgili belgelerde; senin Claude'un için ayrıca `docs/claude-handoff.md` var.

## 1. Önce yapman gerekenler (5 dakika)

1. **Güncel `main`'i çek:** `git checkout main && git pull`.
   - `onurtamer` dalın artık `main`'in içinde. Yeni işlere güncel `main`'den yeni bir dal açarak başla.
2. **`.env` dosyana yeni ayarlar ekle** (örnek: `.env.example`):
   - `APP_JWT_SECRET=` **zorunlu.** Üretmek için `python scripts/generate-jwt-secret.py`. Eski varsayılan anahtar artık **hiçbir ortamda kabul edilmiyor**; ayarlamazsan uygulama açılmaz.
   - `APP_SEED_DEMO_DATA_ENABLED=true`: yalnızca yerelde. Demo hesaplar (`demo@…`, `driver@…`, parola `123456`) artık sadece bu ayar açıkken oluşuyor.
   - İsteğe bağlı: `APP_PUSH_VAPID_PUBLIC_KEY` / `APP_PUSH_VAPID_PRIVATE_KEY` (bildirimler için, `python scripts/generate-vapid-keys.py`).
3. **Veritabanı:** Artık Flyway yönetiyor (`src/main/resources/db/migration`). Önce yedek al (`scripts/backup-db.ps1`). Eski yerel veritabanında ilk açılışı `APP_JPA_DDL_AUTO=update` ile yap, sonra `validate` yaz.
4. Uygulama artık proje kökündeki `.env` dosyasını **kendiliğinden okuyor**; ortam değişkenlerini elle vermene gerek yok.

## 2. Senin dalından ne aldım

Hepsini aldım: WebSocket/JWT, IP bazlı giriş sınırı, CSP ve güvenlik başlıkları, tek tip hata yanıtları, etkinlik rotası düzeltmesi, biniş onayı, kurumsal tema. Çakışmaları çözdüm. Yeni arayüz parçalarını yeni renklere çevirdim (aşağıya bak). CSP'yi Google Haritalar'ın çalışacağı şekilde biraz genişlettim.

## 3. Neler değişti

**Marka: "Atla!"**
- Yeni ad, logo, Bricolage Grotesque + Onest yazı tipleri.
- Zeytin yeşili tek ana renk, sarı yalnızca "kazanç/fırsat" için.
- Eski krem/kiremit paleti (`--kiremit`, `--adacayi`) **kaldırıldı**. Renkler için `docs/design-tokens.md`; bileşenlerde sabit hex renk kullanma.
- Puanın adı artık **"Atla Puan"**.

**Biniş/iniş noktası kuralları (en önemli değişiklik)**
- Yolcu artık önce **ESHOT otobüs durağında** (12 bin durak, İzmir açık verisi), yoksa ana caddede, en son ara sokakta alınıyor.
- Otoyol, rampa, kavşak, köprü ve tünel kesin yasak. Altınyol gibi hızlı yollarda yalnızca durak cebinde durulabiliyor.
- Yürüme mesafesi Google'ın gerçek yaya rotasıyla hesaplanıyor.
- Ayrıntı: `docs/transport-stop-rules.md`. İzmir'in 25 gerçek rotasıyla test edildi: `docs/izmir-rota-raporu.md`.

**Yeni özellikler** (her biri tek bir ayarla kapatılabiliyor; liste ve "nasıl silinir": `docs/features/README.md`)
- Puanlama ve şikâyet; puanı düşen sürücü otomatik incelemeye alınıyor.
- Biniş PIN'i.
- Yolculuğu paylaşma linki ve acil durum butonu.
- Anlık bildirimler (Web Push) ve "sürücün yaklaşıyor" uyarısı.
- "Gelmedi" kuralı.
- "Burada araç durulmaz" bildirimi.
- Rezervasyon iptali ve iadesi.
- Etkinliğe giden sürücüler.
- Davet kodu.
- KVKK: onay kutuları, verimi indir, hesabımı sil. **Yasal metinler taslak, avukat onayı bekliyor.**

**Bekleyen özellikler:** Uygulama içi mesajlaşma, kullanıcı engelleme ve "aynı ikili sınırı" yazıldı ama şimdilik `main`'e alınmadı. Yerelde ayrı bir dalda (`ek-ozellikler/sohbet-engelleme`, henüz push edilmedi) bekliyorlar; ileride değerlendireceğiz.

## 4. Kapatılan güvenlik açıkları

- **JWT imza anahtarı:** Herkesin bildiği varsayılan değer, yalnızca "prod" profilinde reddediliyordu, ama Docker kurulumu o profili açmıyordu. Yani biri istediği hesap (admin dahil) için geçerli token üretebilirdi. Artık her ortamda reddediliyor.
- **Demo hesaplar:** `123456` parolalı demo hesap her açılışta, yayında bile oluşturuluyordu. Artık yalnızca açık izinle oluşuyor.

## 5. Testler ve otomatik kontroller

Ayrıntı: `docs/testing.md`

| Komut (proje kökünde) | Ne yapar |
|---|---|
| `.\scripts\maven.ps1 test` | Birim testleri (veritabanı gerekmez) |
| `.\scripts\test-integration.ps1` | 32 entegrasyon + güvenlik testi, ayrı test veritabanı `social_db_it` |
| `.\scripts\test-e2e.ps1` | Playwright ile gerçek tarayıcıda uçtan uca test (ilk seferde Chromium indirir) |

- GitHub'da her push'ta **CI** çalışıyor: birim, entegrasyon ve uçtan uca testler ile ön yüz derlemesi.
- **Güvenlik taramaları** da çalışıyor: sızmış sır (gitleaks), açıklı kütüphane (OSV), kod analizi (Semgrep), npm audit.
- Sonuçlar repo → **Actions** sekmesinde. Kırmızı bir iş görürsen tıklayınca hangi testin neden kırıldığı yazıyor.
- **Yeni bir uç nokta eklersen:** `src/test/java/com/startup/social/it/` altındaki güvenlik testlerine bir satır ekle. "Girişsiz 401 alıyor mu?", "başkası erişebiliyor mu?" gibi.

## 6. Dikkat

- `.env`, `*.log` ve test çıktıları git'e girmez; yine de commit'ten önce bir bak.
- Google anahtarı git geçmişinde bir dönem açıkta kalmıştı. Yenilenmesi ve kısıtlanması gerekiyor: `docs/google-api-guvenlik.md`.
- Hukuki konular (masraf paylaşımı ↔ korsan taşımacılık, KVKK): `docs/legal/avukata-sorular.md`.
