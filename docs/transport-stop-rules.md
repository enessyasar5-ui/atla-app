# Yolcu alma / bırakma kuralları (ulaşım)

Amaç: sürücünün yolcuyu **aracın yasal ve güvenle durabileceği** bir yerde alıp bırakması.
Otoyola, rampaya, kavşağın ortasına ya da hızlı yolun şeridine nokta düşmemeli.

## Nasıl çalışır

1. **Yol sınıflandırma** — `RoadRules` (`TurkishRoadRules`): Google Routes adımlarının talimat metni, manevrası ve uzunluğu.
   | Sınıf | Örnek | Sonuç |
   |---|---|---|
   | `NO_STOP` (kesin yasak) | O-xx otoyol, "Otoyolu", "Çevre Yolu", RAMP_* manevrası, rampa/çıkış, köprü, tünel, viyadük, alt/üst geçit, döner kavşak çevresi (±80 m), her dönüş noktası (±30 m) | ESHOT durağı olsa bile durulmaz |
   | `BUS_STOP_ONLY` | Şehirlerarası D-yolu ("İzmir-Çanakkale Yolu/D550"), ayardaki hızlı yollar | Yalnızca ESHOT durak cebinde |
   | `DOUBTFUL` (belirsiz) | Altınyol (= "Anadolu Cd./D550", >2.5 km ya da şerit birleşmesiyle giriş), türü bilinmeyen yol ("Sağa dönün") | Uygulama yalnızca ESHOT durağını seçer; yolcu isterse uyarıyı onaylayıp kendi noktasını seçer |
   | `SIDE_STREET` | "Sk.", "Sokağı" | Son çare |
   | `MAIN_STREET` | Cd., Blv., Meydan, **Yanyolu** | Serbest |
2. **Nokta seçimi** — `StopPointSelector`, öncelik:
   1. **ESHOT durağı**: rota çizgisine ≤ 22 m, aracın gidiş yönünün **sağında** (karşı şerit değil), `NO_STOP` dışında.
      Cadde noktasından en fazla 400 m daha fazla yürüme gerektirse de tercih edilir.
   2. **Ana cadde** (ara sokaktan en fazla 300 m daha fazla yürüme gerektirse de tercih edilir).
   3. **Ara sokak**.
   Hiçbiri yoksa eşleşme `NO_SAFE_STOP_POINT` ile reddedilir.
3. **Gerçek yürüme mesafesi** — `WalkingDistanceService` (Google Routes, `WALK`). Uygun görünen eşleşmede
   kuş uçuşu mesafe yaya rotasıyla değiştirilir. Gerçek yol, seçilen yarıçapın 1.5 katından (en az +250 m) uzunsa
   reddedilir (ör. otoyolun karşısındaki nokta: kuş uçuşu 300 m, yürüyerek 4.4 km).

4. **Gece (22:00–06:00)** — `NightRule`: ara sokak seçilmez, yürüme sınırı %30 kısalır. Yolcu ara sokağı ancak uyarıyı onaylayarak kendisi seçer.

## Veriler ve ayarlar

- ESHOT durakları: `src/main/resources/data/eshot-duraklar.csv` (≈12 bin durak). Kaynak: İzmir Büyükşehir Belediyesi
  Açık Veri Portalı, `eshot-otobus-duraklari` veri seti, İBB Açık Veri Lisansı. Yenilemek için `python scripts/update-eshot-stops.py`.
- Hızlı yol listesi: `app.transport.bus-stop-only-roads` (boşsa varsayılan: Yeşildere, Mürselpaşa).
- Rota adımları `route_offers.route_steps_json` içinde saklanır; kural değişince rotalar Google'a yeniden
  sorulmadan yeniden sınıflandırılır. Adımları kurtarılamayan eski rotalarda yalnızca ESHOT duraklarında durulur.

## Bilinen sınırlar

- Google yol tipini vermiyor; sınıflandırma talimat metninden. Yeni bir şehirde ilk iş, gerçek rotaların
  adımlarına bakıp `RoadRulesIzmirTest` benzeri test eklemek.
- ESHOT verisi yalnızca İzmir; başka şehirde durak önceliği devre dışı kalır, cadde kuralları çalışır.
- Durağın "hangi tarafta" olduğu yol ortası çizgisine göre hesaplanır; çok geniş bulvarlarda 3 m'den yakın
  duraklar iki yöne de kabul edilir.
