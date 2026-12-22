# AI Görev / Onboarding — SOCIAL

Bu dosya, projede **basit işler** için kullanılan herhangi bir yapay zekaya "önce bunu oku" diye verilir.
Amaç: her seferinde sıfırdan anlatmamak + saatlerce yanlış yola sapmamak.

> Karmaşık/teşhis gerektiren işler (çapraz dosya, "çalışmıyor ama neden bilmiyorum",
> async/state/pointer bug'ları, mimari/veri modeli) bu akışa UYGUN DEĞİLDİR — onları sahibine bırak.

---

## 1. Proje
- Kök: `C:\Users\KOC\IdeaProjects\SOCIAL`
- Backend: Spring Boot (Java 21, MySQL) — `src/`
- Frontend: Vite + React + TypeScript — `frontend/`
- Daha fazla bağlam: kökteki `CLAUDE.md`, `AGENTS.md`, `docs/`

## 2. Çalıştırma (PowerShell)
- **Frontend (5173):** `Set-Location C:\Users\KOC\IdeaProjects\SOCIAL\frontend; npm run dev`
  - HMR var; frontend-only değişiklikte yeniden başlatma gerekmez, tarayıcıda Ctrl+Shift+R yeter.
- **Backend (8080):** `Set-Location C:\Users\KOC\IdeaProjects\SOCIAL; $env:APP_DB_PASSWORD='<MySQL root parolası>'; .\scripts\run-backend.ps1`
  - Hazır işareti: logta `Started SocialApplication`. **Java kodu değişince mutlaka yeniden başlat.**
  - MySQL 3306 açık olmalı. Parola `.env` içinde `APP_DB_PASSWORD` (ASLA commit etme).
- Demo login (şifre hepsi `123456`): sürücü `driver@ornek-sirket.example`, yolcu `demo@ornek-sirket.example`.

## 3. ✅ Doğrulama — ZORUNLU
Değişiklikten sonra **mutlaka** çalıştır:
```
Set-Location C:\Users\KOC\IdeaProjects\SOCIAL\frontend
npx vite build
```
**EXIT 0 olmalı.**
⚠️ `npm run build` / `tsc -b` ~100 ESKİ hata verir — bunlar senin değişikliğin değil. **Panikleme, doğrulamayı `vite build` ile yap.**
Backend doğrulama: `Set-Location C:\Users\KOC\IdeaProjects\SOCIAL; .\scripts\maven.ps1 -q -DskipTests compile` (EXIT 0).

## 4. Güvenlik ağı (kurallar)
1. İşe başlamadan: çalışan durum commit'li mi kontrol et (`git status`). Değilse sahibine sor.
2. **Sadece sana verilen dosya(lar)a dokun.** Başka dosya açma.
3. **Secret yazma/loglama yok** (`.env`, parolalar, API key'ler).
4. Mimari/veri modeli değiştirme. DTO ekleme, endpoint ekleme = sahibine sor.
5. Bittiğinde `vite build` EXIT 0 + ne yaptığını 2 cümleyle özetle.

## 5. Dur ve devret sinyali
Bir işi **2 deneme veya ~20 dakikada** çözemediysen DURDUR. Döngüye girme, "düzelteyim derken bozma".
Ne denediğini ve nerede takıldığını yazıp sahibine bırak.

---

## 6. Görev şablonu (sahibi doldurur, AI'ya verir)
```
HEDEF (tek cümle, ölçülebilir):
  Örn: "Yolcu ekranında 'Sürücüleri bul' butonunun rengi adaçayı yeşili olsun."

KAPSAM (sadece bu):
  Dosya: frontend/src/pages/....tsx
  Satır/bölge (varsa): ...
  DOKUNMA: başka dosya yok.

KABUL KRİTERİ:
  - npx vite build → EXIT 0
  - Gözlenecek davranış: ...

YASAKLAR:
  - Başka dosyaya dokunma, secret yazma, mimari/endpoint değiştirme.

BİTİNCE:
  - vite build sonucunu + 2 cümle özet ver.
```
