# İzmir rota raporu — nerede yolcu alınabilir?

Kaynak: `src/test/resources/izmir-routes.json` (Google Routes, 25 rota). `RoadRulesFieldTest` üretir.

Sınıflar: **YASAK** (otoyol/rampa/tünel…), **DURAK** (yalnız ESHOT durak cebinde), **ŞÜPHELİ** (yolcu isterse kendi seçer), **CADDE** (serbest), **SOKAK** (son çare). Yanlış gördüğün satırı işaretle.

## Menemen → Bayraklı

| m | uzunluk | manevra | talimat | sınıf |
|---|---|---|---|---|
| 0 | 34 | DEPART | Kumru Çk. yönünden Kumru Sk. konumuna doğru Kuzey yönünde ilerleyin | SOKAK |
| 34 | 219 | TURN_RIGHT | Kumru Sk. yönünde sağa dönün | SOKAK |
| 253 | 164 | TURN_RIGHT | Atatürk Cd. yönünde sağa dönün | CADDE |
| 417 | 265 | NAME_CHANGE | Altuğ Karaburun Cd. yönünde devam edin | CADDE |
| 682 | 112 | TURN_LEFT | İzmir-Çanakkale Yolu/D550 yönünde sola dönün | DURAK |
| 794 | 403 | MERGE | İzmir-Çanakkale Yolu/D550 girin | DURAK |
| 1197 | 3773 | TURN_LEFT | İzmir-Çanakkale Yolu/D550 üzerinde kalmak için soldan ilerleyin | DURAK |
| 4970 | 502 | RAMP_RIGHT | Seyrek/Çeşme yönündeki rampaya girin | **YASAK** |
| 5472 | 15230 | MERGE | İzmir Çevre Yolu/O-30/E87 girin | **YASAK** |
| 20702 | 616 | RAMP_RIGHT | Karşıyaka (Batı) çıkışına girin | **YASAK** |
| 21318 | 2586 | MERGE | Anadolu Cd./D550 girin | ŞÜPHELİ |
| 23904 | 281 | STRAIGHT | Anadolu Cd./D550 boyunca ilerlemek için düz devam edin | CADDE |
| 24185 | 1677 | STRAIGHT | Anadolu Cd./D550 boyunca ilerlemek için düz devam edin | CADDE |
| 25862 | 5455 | TURN_LEFT | Anadolu Cd./D550 üzerinde kalmak için soldan ilerleyin | ŞÜPHELİ |
| 31317 | 80 | TURN_RIGHT | Sağa dönün | ŞÜPHELİ |
| 31397 | 215 | TURN_RIGHT | Sağa dönün | ŞÜPHELİ |
| 31612 | 880 | TURN_RIGHT | Sağa dönün | ŞÜPHELİ |

## Çiğli → Bornova Metro

| m | uzunluk | manevra | talimat | sınıf |
|---|---|---|---|---|
| 0 | 50 | DEPART | 8411. Sk. yönünden 8412/2. Sk. konumuna doğru Kuzeydoğu yönünde ilerleyin | SOKAK |
| 50 | 31 | TURN_RIGHT | 8412/2. Sk. yönünde sağa dönün | SOKAK |
| 81 | 72 | TURN_LEFT | 8412/2. Sk. boyunca ilerlemek için sola dönün | SOKAK |
| 153 | 146 | NAME_CHANGE | 8410. Sk. yönünde devam edin | SOKAK |
| 299 | 149 | TURN_RIGHT | 8129. Sk. yönünde sağa dönün | SOKAK |
| 448 | 178 | TURN_RIGHT | 8129. Sk. boyunca ilerlemek için sağa dönün | SOKAK |
| 626 | 528 | TURN_RIGHT | Maltepe Cd. yönünde sağa dönün | CADDE |
| 1154 | 1436 | TURN_LEFT | Anadolu Cd./D550 yönünde sola dönün | CADDE |
| 2590 | 11355 | RAMP_RIGHT | Bornova/Çevreyolu yönünde İzmir Çevre Yolu/O-30/E87 girmek için hafif sağa yönelin | **YASAK** |
| 13945 | 591 | RAMP_RIGHT | Bornova yönündeki 12 çıkışına girin | **YASAK** |
| 14536 | 494 | TURN_LEFT | Yüzbaşı İbrahim Hakkı Cd. yönünde sola dönün | CADDE |
| 15030 | 181 | ROUNDABOUT_RIGHT | Döner kavşaktan Gediz Cd. yönündeki 1. çıkışa girin | CADDE |
| 15211 | 164 | TURN_LEFT | 550. Sk. yönünde sola dönün | SOKAK |
| 15375 | 140 | TURN_RIGHT | 521/1. Sk yönünde sağa dönün | SOKAK |
| 15515 | 214 | TURN_LEFT | Mustafa Kemal Cd. yönünde sola dönün | CADDE |
| 15729 | 166 | TURN_RIGHT | 159. Sk. yönünde sağa dönün | SOKAK |
| 15895 | 103 | TURN_LEFT | Süvari Cd. yönünde sola dönün | CADDE |
| 15998 | 182 | TURN_RIGHT | 156. Sk. yönünde sağa dönün | SOKAK |

## Mavişehir → Alsancak Gar

| m | uzunluk | manevra | talimat | sınıf |
|---|---|---|---|---|
| 0 | 66 | DEPART | Aziz Nesin Blv. yönünde Güney ilerleyin | CADDE |
| 66 | 486 | TURN_LEFT | Aziz Nesin Blv. yönünde sola dönün | CADDE |
| 552 | 793 | TURN_RIGHT | Nevzat Çobanoğlu Blv yönünde sağa dönün | CADDE |
| 1345 | 89 | ROUNDABOUT_RIGHT | Döner kavşaktan 3. çıkışa girin | ŞÜPHELİ |
| 1434 | 794 | NAME_CHANGE | 6436/1 Sk yönünde devam edin | SOKAK |
| 2228 | 108 | ROUNDABOUT_RIGHT | Döner kavşaktan Caher Dudayev Blv yönündeki 2. çıkışa girin | CADDE |
| 2336 | 853 | TURN_LEFT | Caher Dudayev Blv üzerinde kalmak için soldan ilerleyin | CADDE |
| 3189 | 672 | TURN_RIGHT | Gün Sazak Bulvari/Ordu Blv yönünde sağa dönün | CADDE |
| 3861 | 81 | TURN_LEFT | Girne Blv yönünde sola dönün | CADDE |
| 3942 | 338 | RAMP_RIGHT | Konak/Aydin/İstanbul/Ankara yönündeki rampaya girin | **YASAK** |
| 4280 | 1461 | MERGE | Anadolu Cd./D550 girin | ŞÜPHELİ |
| 5741 | 5996 | TURN_LEFT | Anadolu Cd./D550 üzerinde kalmak için soldan ilerleyin | ŞÜPHELİ |
| 11737 | 1606 | RAMP_RIGHT | Alsancak çıkışına girin | **YASAK** |
| 13343 | 438 | MERGE | Liman Cd. girin | CADDE |
| 13781 | 176 | STRAIGHT | Atatürk Cd. yönünde dümdüz ilerleyin | CADDE |
| 13957 | 59 | TURN_RIGHT | 1462. Sk. yönünde sağa dönün | SOKAK |
| 14016 | 39 | TURN_RIGHT | 1458. Sk. yönünde sağa dönün | SOKAK |
| 14055 | 70 | TURN_LEFT | 1463. Sk. yönünde sola dönün | SOKAK |

## Bostanlı → Bayraklı

| m | uzunluk | manevra | talimat | sınıf |
|---|---|---|---|---|
| 0 | 8 | DEPART | 1735. Sk. yönünden Bestekar Yusuf Nalkesen Sok. konumuna doğru Kuzeybatı yönünde ilerleyin | SOKAK |
| 8 | 65 | TURN_RIGHT | Bestekar Yusuf Nalkesen Sok. yönünde sağa dönün | SOKAK |
| 73 | 40 | TURN_LEFT | Bestekar Sadi Hoşses Sk yönünde sola dönün | SOKAK |
| 113 | 412 | TURN_RIGHT | 6323. Sk. yönünde sağa dönün | SOKAK |
| 525 | 86 | ROUNDABOUT_RIGHT | Döner kavşaktan Caher Dudayev Blv yönündeki 1. çıkışa girin | CADDE |
| 611 | 853 | TURN_LEFT | Caher Dudayev Blv üzerinde kalmak için soldan ilerleyin | CADDE |
| 1464 | 672 | TURN_RIGHT | Gün Sazak Bulvari/Ordu Blv yönünde sağa dönün | CADDE |
| 2136 | 81 | TURN_LEFT | Girne Blv yönünde sola dönün | CADDE |
| 2217 | 338 | RAMP_RIGHT | Konak/Aydin/İstanbul/Ankara yönündeki rampaya girin | **YASAK** |
| 2555 | 1461 | MERGE | Anadolu Cd./D550 girin | ŞÜPHELİ |
| 4016 | 5455 | TURN_LEFT | Anadolu Cd./D550 üzerinde kalmak için soldan ilerleyin | ŞÜPHELİ |
| 9471 | 80 | TURN_RIGHT | Sağa dönün | ŞÜPHELİ |
| 9551 | 215 | TURN_RIGHT | Sağa dönün | ŞÜPHELİ |
| 9766 | 880 | TURN_RIGHT | Sağa dönün | ŞÜPHELİ |

## Karşıyaka Çarşı → Konak

| m | uzunluk | manevra | talimat | sınıf |
|---|---|---|---|---|
| 0 | 828 | DEPART | Doç. Dr. Bahriye Üçok Blv. yönünden Berin Taşan Sk konumuna doğru Kuzey yönünde ilerleyin | CADDE |
| 828 | 43 | ROUNDABOUT_RIGHT | Döner kavşaktan Cevdet Bilsay Cd. yönündeki 1. çıkışa girin | CADDE |
| 871 | 119 | TURN_LEFT | Zübeyde Hanım Cd. yönünde sola dönün | CADDE |
| 990 | 1195 | MERGE | Anadolu Cd./D550 girin | ŞÜPHELİ |
| 2185 | 6208 | TURN_LEFT | Anadolu Cd./D550 üzerinde kalmak için soldan ilerleyin | ŞÜPHELİ |
| 8393 | 1896 | TURN_LEFT | Isparta - İzmir Yolu/Mürselpaşa Blv/Sivrihisar - Afyon - İzmir Yolu/D300/D550 üzerinde devam etmek için soldan ilerleyin | DURAK |
| 10289 | 276 | RAMP_RIGHT | Basmane/Şehir Merkezi çıkışına girin | **YASAK** |
| 10565 | 661 | STRAIGHT | Isparta - İzmir Yolu/Mürsel Paşa Blv/Sivrihisar - Afyon - İzmir Yolu yönünde dümdüz ilerleyin | DURAK |
| 11226 | 512 | ROUNDABOUT_RIGHT | 9 Eylül Meydanı döner kavşağından Gazi Blv. yönündeki 5. çıkışa girin | CADDE |
| 11738 | 424 | TURN_LEFT | Gazi Osman Paşa Blv. yönünde sola dönün | CADDE |
| 12162 | 231 | NAME_CHANGE | Eşrefpaşa Cd. yönünde devam edin | CADDE |
| 12393 | 116 | TURN_RIGHT | 920. Sk. yönünde sağa dönün | SOKAK |
| 12509 | 43 | TURN_LEFT | 920. Sk. boyunca ilerlemek için sola dönün | SOKAK |
| 12552 | 130 | TURN_RIGHT | 920. Sk. boyunca ilerlemek için sağa dönün | SOKAK |
| 12682 | 279 | TURN_LEFT | Anafartalar Cd. yönünde sola dönün | CADDE |
| 12961 | 213 | TURN_LEFT | Anafartalar Cd. boyunca ilerlemek için sola dönün | CADDE |
| 13174 | 24 | NAME_CHANGE | İzmir Valiliği İç yolu yönünde devam edin | ŞÜPHELİ |

## Çiğli AOSB → Karşıyaka Çarşı

| m | uzunluk | manevra | talimat | sınıf |
|---|---|---|---|---|
| 0 | 281 | DEPART | 10039. Sk. yönünden 10037. Sk. konumuna doğru Kuzey yönünde ilerleyin | SOKAK |
| 281 | 639 | UTURN_LEFT | 10037. Sk. konumunda U dönüşü yapın | SOKAK |
| 920 | 628 | TURN_LEFT | 10035. Sk. yönünde sola dönün | SOKAK |
| 1548 | 254 | TURN_RIGHT | Mustafa Kemal Atatürk Blv. yönünde sağa dönün | CADDE |
| 1802 | 60 | TURN_SLIGHT_RIGHT | Eski Havaalanı Cd. yönünde hafif sağa yönelin | CADDE |
| 1862 | 765 | MERGE | Eski Havaalanı Cd. girin | CADDE |
| 2627 | 321 | RAMP_RIGHT | Karşıyaka/Havalimanı yönündeki rampaya girin | **YASAK** |
| 2948 | 5619 | MERGE | İzmir Çevre Yolu/O-30/E87 girin | **YASAK** |
| 8567 | 616 | RAMP_RIGHT | Karşıyaka (Batı) çıkışına girin | **YASAK** |
| 9183 | 2586 | MERGE | Anadolu Cd./D550 girin | ŞÜPHELİ |
| 11769 | 281 | STRAIGHT | Anadolu Cd./D550 boyunca ilerlemek için düz devam edin | CADDE |
| 12050 | 382 | STRAIGHT | Anadolu Cd./D550 boyunca ilerlemek için düz devam edin | CADDE |
| 12432 | 121 | TURN_RIGHT | 1830/2. Sk. yönünde sağa dönün | SOKAK |
| 12553 | 898 | ROUNDABOUT_RIGHT | Döner kavşaktan Doç. Dr. Bahriye Üçok Blv. yönündeki 2. çıkışa girin | CADDE |
| 13451 | 107 | ROUNDABOUT_RIGHT | Döner kavşaktan 4. çıkışa girin ve Doç. Dr. Bahriye Üçok Blv. boyunca ilerleyin | CADDE |

## Bornova Metro → Balçova

| m | uzunluk | manevra | talimat | sınıf |
|---|---|---|---|---|
| 0 | 95 | DEPART | 156. Sk. yönünden Fevzi Çakmak Cd. konumuna doğru Güneydoğu yönünde ilerleyin | SOKAK |
| 95 | 246 | TURN_RIGHT | Fevzi Çakmak Cd. yönünde sağa dönün | CADDE |
| 341 | 489 | TURN_RIGHT | Sağa dönün | ŞÜPHELİ |
| 830 | 526 | ROUNDABOUT_RIGHT | Döner kavşaktan Ankara Cd. Yanyolu yönündeki 2. çıkışa girin | CADDE |
| 1356 | 81 | RAMP_LEFT | Liman/Alsancak/Konak yönünde soldaki rampaya girin | **YASAK** |
| 1437 | 3864 | MERGE | Ankara Cd./Isparta - İzmir Yolu/Sivrihisar - Afyon - İzmir Yolu/İstanbul - İzmir Otoyolu/D300 girin | **YASAK** |
| 5301 | 1896 | TURN_LEFT | Isparta - İzmir Yolu/Mürselpaşa Blv/Sivrihisar - Afyon - İzmir Yolu/D300/D550 üzerinde devam etmek için soldan ilerleyin | DURAK |
| 7197 | 276 | RAMP_RIGHT | Basmane/Şehir Merkezi çıkışına girin | **YASAK** |
| 7473 | 661 | STRAIGHT | Isparta - İzmir Yolu/Mürsel Paşa Blv/Sivrihisar - Afyon - İzmir Yolu yönünde dümdüz ilerleyin | DURAK |
| 8134 | 1000 | ROUNDABOUT_RIGHT | 9 Eylül Meydanı döner kavşağından Gazi Blv. yönündeki 5. çıkışa girin | CADDE |
| 9134 | 655 | TURN_LEFT | Cumhuriyet Blv yönünde sola dönün | CADDE |
| 9789 | 4314 | NAME_CHANGE | Mustafa Kemal Sahil Blv. yönünde devam edin | CADDE |
| 14103 | 1709 | TURN_RIGHT | Mustafa Kemal Sahil Blv. üzerinde kalmak için sağdan ilerleyin | CADDE |
| 15812 | 95 | TURN_SLIGHT_LEFT | Ş. B. Ali Resmi Tufan Cd. yönünde hafif sola yönelin | CADDE |
| 15907 | 298 | NAME_CHANGE | Ş. B. Ali Resmi Tufan Cd. yönünde devam edin | CADDE |
| 16205 | 552 | ROUNDABOUT_RIGHT | Döner kavşakta, Ay Sk. üzerinden düz devam edin | SOKAK |
| 16757 | 420 | TURN_RIGHT | Mithatpaşa Cd. yönünde sağa dönün | CADDE |
| 17177 | 241 | TURN_SLIGHT_RIGHT | Mithatpaşa Cd. Yanyolu yönünde hafif sağa dönün | CADDE |
| 17418 | 542 | ROUNDABOUT_RIGHT | Döner kavşaktan 2. çıkışa girin ve Mithatpaşa Cd. Yanyolu boyunca ilerleyin | CADDE |
| 17960 | 299 | TURN_LEFT | Sarmaşık Cd. yönünde sola dönün | CADDE |
| 18259 | 62 | ROUNDABOUT_RIGHT | Döner kavşaktan 1. çıkışa girin ve Sarmaşık Cd. boyunca ilerleyin | CADDE |
| 18321 | 284 | TURN_LEFT | Timurlenk Sk. yönünde sola dönün | SOKAK |
| 18605 | 213 | TURN_RIGHT | Yeşil Cami Sk. yönünde sağa dönün | SOKAK |

## Ege Üni → Fuar

| m | uzunluk | manevra | talimat | sınıf |
|---|---|---|---|---|
| 0 | 271 | DEPART | Ege Ünv. yönünden Güney yönünde ilerleyin | ŞÜPHELİ |
| 271 | 1062 | TURN_RIGHT | Ege Ünv. boyunca ilerlemek için sağa dönün | ŞÜPHELİ |
| 1333 | 852 | ROUNDABOUT_RIGHT | Döner kavşaktan Ege Ünv. Ögrenci Köyü İç Yol yönündeki 1. çıkışa girin | ŞÜPHELİ |
| 2185 | 19 | MERGE | Üniversite Cd. girin | CADDE |
| 2204 | 640 | ROUNDABOUT_RIGHT | Döner kavşaktan Ankara Cd. Yanyolu yönündeki 3. çıkışa girin | CADDE |
| 2844 | 81 | RAMP_LEFT | Liman/Alsancak/Konak yönünde soldaki rampaya girin | **YASAK** |
| 2925 | 3864 | MERGE | Ankara Cd./Isparta - İzmir Yolu/Sivrihisar - Afyon - İzmir Yolu/İstanbul - İzmir Otoyolu/D300 girin | **YASAK** |
| 6789 | 1896 | TURN_LEFT | Isparta - İzmir Yolu/Mürselpaşa Blv/Sivrihisar - Afyon - İzmir Yolu/D300/D550 üzerinde devam etmek için soldan ilerleyin | DURAK |
| 8685 | 276 | RAMP_RIGHT | Basmane/Şehir Merkezi çıkışına girin | **YASAK** |
| 8961 | 309 | TURN_RIGHT | 1397. Sk. yönünde sağa dönün | SOKAK |
| 9270 | 88 | STRAIGHT | Dümdüz ilerleyin | ŞÜPHELİ |

## Buca Koop → Konak

| m | uzunluk | manevra | talimat | sınıf |
|---|---|---|---|---|
| 0 | 54 | DEPART | 552. Sk. yönünde Kuzeydoğu ilerleyin | SOKAK |
| 54 | 9 | TURN_RIGHT | 552. Sk. yönünde sağa dönün | SOKAK |
| 63 | 27 | TURN_LEFT | 88. Sk. yönünde sola dönün | SOKAK |
| 90 | 464 | TURN_LEFT | Erdem Cd. yönünde sola dönün | CADDE |
| 554 | 536 | ROUNDABOUT_RIGHT | Döner kavşaktan 1. çıkışa girin ve Erdem Cd. boyunca ilerleyin | CADDE |
| 1090 | 224 | MERGE | Gazi Osman Paşa Cd. girin | CADDE |
| 1314 | 581 | ROUNDABOUT_RIGHT | Döner kavşaktan İstiklal Cd. yönündeki 3. çıkışa girin | CADDE |
| 1895 | 38 | TURN_LEFT | 869/1. Sk. yönünde sola dönün | SOKAK |
| 1933 | 698 | TURN_RIGHT | 367. Sk. yönünde sağa dönün | SOKAK |
| 2631 | 69 | TURN_RIGHT | Onat Cd. yönünde sağa dönün | CADDE |
| 2700 | 1099 | ROUNDABOUT_RIGHT | Döner kavşaktan 806. Sk./Homeros Blv yönündeki 3. çıkışa girin | CADDE |
| 3799 | 2180 | ROUNDABOUT_RIGHT | Döner kavşaktan Konak Tüneli yönündeki 2. çıkışa girin | **YASAK** |
| 5979 | 109 | RAMP_RIGHT | Halil Rıfat Paşa Cd. çıkışına girin | **YASAK** |
| 6088 | 181 | TURN_LEFT | Soldan devam edin | ŞÜPHELİ |
| 6269 | 106 | RAMP_LEFT | Halil Rıfat Paşa Cd. yönündeki rampaya doğru sola yönelin | **YASAK** |
| 6375 | 112 | TURN_SLIGHT_RIGHT | Halil Rıfat Paşa Cd. yönünde hafif sağa dönün | CADDE |
| 6487 | 137 | STRAIGHT | Birleşmiş Milletler Cd. yönünde dümdüz ilerleyin | CADDE |
| 6624 | 97 | TURN_LEFT | Halil Rıfat Paşa Cd. yönünde sola dönün | CADDE |
| 6721 | 121 | TURN_RIGHT | 451. Sk. yönünde sağa dönün | SOKAK |
| 6842 | 55 | TURN_LEFT | 452. Sk. yönünde sola dönün | SOKAK |
| 6897 | 62 | TURN_LEFT | 452. Sk. boyunca ilerlemek için sola dönün | SOKAK |
| 6959 | 294 | TURN_RIGHT | 846. Sk. yönünde sağa dönün | SOKAK |
| 7253 | 117 | TURN_LEFT | Anafartalar Cd. yönünde sola dönün | CADDE |
| 7370 | 24 | NAME_CHANGE | İzmir Valiliği İç yolu yönünde devam edin | ŞÜPHELİ |

## Buca Koop → Bayraklı

| m | uzunluk | manevra | talimat | sınıf |
|---|---|---|---|---|
| 0 | 54 | DEPART | 552. Sk. yönünde Kuzeydoğu ilerleyin | SOKAK |
| 54 | 9 | TURN_RIGHT | 552. Sk. yönünde sağa dönün | SOKAK |
| 63 | 27 | TURN_LEFT | 88. Sk. yönünde sola dönün | SOKAK |
| 90 | 464 | TURN_LEFT | Erdem Cd. yönünde sola dönün | CADDE |
| 554 | 536 | ROUNDABOUT_RIGHT | Döner kavşaktan 1. çıkışa girin ve Erdem Cd. boyunca ilerleyin | CADDE |
| 1090 | 224 | MERGE | Gazi Osman Paşa Cd. girin | CADDE |
| 1314 | 581 | ROUNDABOUT_RIGHT | Döner kavşaktan İstiklal Cd. yönündeki 3. çıkışa girin | CADDE |
| 1895 | 38 | TURN_LEFT | 869/1. Sk. yönünde sola dönün | SOKAK |
| 1933 | 698 | TURN_RIGHT | 367. Sk. yönünde sağa dönün | SOKAK |
| 2631 | 69 | TURN_RIGHT | Onat Cd. yönünde sağa dönün | CADDE |
| 2700 | 1099 | ROUNDABOUT_RIGHT | Döner kavşaktan 806. Sk./Homeros Blv yönündeki 3. çıkışa girin | CADDE |
| 3799 | 309 | ROUNDABOUT_RIGHT | Döner kavşaktan Bornova/Karşıyaka/Çanakkale/Manisa/Ankara/İstanbul yönündeki Yeşildere Cd./D300/D550 rampasına doğru 1. çıkışa girin | **YASAK** |
| 4108 | 5434 | MERGE | Yeşildere Cd./D300/D550 girin | DURAK |
| 9542 | 1988 | TURN_RIGHT | Mürselpaşa Blv/D550 üzerinde devam etmek için sağdan ilerleyin, Karşıyaka/Çanakkale/Bayraklı/Smyrna tabelalarını takip edin | DURAK |
| 11530 | 233 | RAMP_RIGHT | 1597/1. Sk çıkışına girin | **YASAK** |
| 11763 | 508 | NAME_CHANGE | 1597/1. Sk hafif sağa döner ve Nursultan Nazarbayev Cd başlar | CADDE |
| 12271 | 95 | ROUNDABOUT_RIGHT | Smyrna Meydanı döner kavşağından 1912. Sk. yönündeki 3. çıkışa girin | CADDE |
| 12366 | 211 | TURN_SLIGHT_LEFT | Nursultan Nazarbayev Cd yönünde hafif sola dönün | CADDE |
| 12577 | 275 | TURN_LEFT | Nursultan Nazarbayev Cd üzerinde kalmak için soldan ilerleyin | CADDE |
| 12852 | 306 | STRAIGHT | Liman/Konak/Havalimanıt/Aydın yönündeki rampaya girin | **YASAK** |
| 13158 | 1788 | MERGE | Mürselpaşa Blv/D550 girin | DURAK |
| 14946 | 80 | TURN_RIGHT | Sağa dönün | ŞÜPHELİ |
| 15026 | 215 | TURN_RIGHT | Sağa dönün | ŞÜPHELİ |
| 15241 | 880 | TURN_RIGHT | Sağa dönün | ŞÜPHELİ |

## Karabağlar → Alsancak Gar

| m | uzunluk | manevra | talimat | sınıf |
|---|---|---|---|---|
| 0 | 10 | DEPART | 5770/16. Sk. yönünden 5770/5. Sk. konumuna doğru Doğu yönünde ilerleyin | SOKAK |
| 10 | 93 | TURN_LEFT | 5770/5. Sk. yönünde sola dönün | SOKAK |
| 103 | 85 | TURN_RIGHT | 5794. Sk. yönünde sağa dönün | SOKAK |
| 188 | 77 | TURN_LEFT | 4032. Sk. yönünde sola dönün | SOKAK |
| 265 | 172 | NAME_CHANGE | 5780. Sk. yönünde devam edin | SOKAK |
| 437 | 9 | TURN_LEFT | 5760. Sk. yönünde sola dönün | SOKAK |
| 446 | 197 | TURN_RIGHT | 5767. Sk. yönünde sağa dönün | SOKAK |
| 643 | 105 | TURN_LEFT | 5758. Sk. yönünde sola dönün | SOKAK |
| 748 | 147 | TURN_RIGHT | 5758/2. Sk. yönünde sağa dönün | SOKAK |
| 895 | 66 | TURN_RIGHT | Yeşillik Cd. Yanyolu yönünde sağa dönün | CADDE |
| 961 | 1132 | TURN_SHARP_LEFT | Yeşillik Cd./D300/D550 yönünde tam sola dönün | CADDE |
| 2093 | 912 | STRAIGHT | Yeşillik Cd./D300/D550 boyunca ilerlemek için düz devam edin | CADDE |
| 3005 | 4767 | TURN_LEFT | Yeşildere Cd./D300/D550 üzerinde devam etmek için soldan ilerleyin | DURAK |
| 7772 | 380 | RAMP_RIGHT | Liman/Alsancak/Stadyum çıkışına girin | **YASAK** |
| 8152 | 65 | MERGE | Şehitler Cd. girin | CADDE |
| 8217 | 184 | STRAIGHT | Liman/Alsancak/Çınarlı çıkışına girin | **YASAK** |
| 8401 | 301 | ROUNDABOUT_RIGHT | Döner kavşaktan Liman/Alsancak yönündeki Halkapınar Kavşağı rampasına doğru 2. çıkışa girin | **YASAK** |
| 8702 | 349 | STRAIGHT | Liman/Alsancak yönündeki rampaya girin | **YASAK** |
| 9051 | 650 | TURN_SLIGHT_LEFT | Halkapınar Kavşağı yönünde hafif sola dönün | ŞÜPHELİ |
| 9701 | 850 | NAME_CHANGE | Liman Cd. yönünde devam edin | CADDE |
| 10551 | 176 | STRAIGHT | Atatürk Cd. yönünde dümdüz ilerleyin | CADDE |
| 10727 | 59 | TURN_RIGHT | 1462. Sk. yönünde sağa dönün | SOKAK |
| 10786 | 39 | TURN_RIGHT | 1458. Sk. yönünde sağa dönün | SOKAK |
| 10825 | 70 | TURN_LEFT | 1463. Sk. yönünde sola dönün | SOKAK |

## Hatay → Bornova Metro

| m | uzunluk | manevra | talimat | sınıf |
|---|---|---|---|---|
| 0 | 379 | DEPART | Şht. Ceysu Ceylan Sk. yönünden 155. Sk. konumuna doğru Güneydoğu yönünde ilerleyin | SOKAK |
| 379 | 1511 | TURN_LEFT | İnönü Cd. yönünde sola dönün | CADDE |
| 1890 | 58 | TURN_RIGHT | Halide Edip Adıvar Cd. yönünde sağa dönün | CADDE |
| 1948 | 1504 | MERGE | Halide Edip Adıvar Cd. girin | CADDE |
| 3452 | 448 | STRAIGHT | Buca/Otogar/Bornova/Karşıyaka yönündeki rampaya girin | **YASAK** |
| 3900 | 87 | MERGE | Yeşillik Cd./D300/D550 girin | ŞÜPHELİ |
| 3987 | 912 | STRAIGHT | Yeşillik Cd./D300/D550 boyunca ilerlemek için düz devam edin | CADDE |
| 4899 | 5986 | TURN_LEFT | Yeşildere Cd./D300/D550 üzerinde devam etmek için soldan ilerleyin | DURAK |
| 10885 | 3222 | TURN_SLIGHT_LEFT | Ankara Asfatli/Isparta - İzmir Yolu/Sivrihisar - Afyon - İzmir Yolu/İstanbul - İzmir Otoyolu/D300 yönünde hafif sola dönün | **YASAK** |
| 14107 | 160 | RAMP_RIGHT | E. Ü. Hastanesi/O-30/Adnan Menderes Havalimanı çıkışına girin | **YASAK** |
| 14267 | 367 | TURN_RIGHT | Sağdan devam edin | ŞÜPHELİ |
| 14634 | 185 | MERGE | Üniversite Cd. girin | CADDE |
| 14819 | 87 | TURN_RIGHT | Üniversite Cd. üzerinde kalmak için sağdan ilerleyin | CADDE |
| 14906 | 44 | TURN_LEFT | Üniversite Cd. boyunca ilerlemek için sola dönün | CADDE |
| 14950 | 198 | ROUNDABOUT_RIGHT | Döner kavşaktan Süvari Sokağı yönündeki 2. çıkışa girin | SOKAK |
| 15148 | 189 | STRAIGHT | 169. Sk. yönünde dümdüz ilerleyin | SOKAK |
| 15337 | 74 | TURN_LEFT | Zafer Cd. yönünde sola dönün | CADDE |
| 15411 | 315 | TURN_RIGHT | Süvari Cd. yönünde sağa dönün | CADDE |
| 15726 | 182 | TURN_RIGHT | 156. Sk. yönünde sağa dönün | SOKAK |

## Narlıdere → Konak

| m | uzunluk | manevra | talimat | sınıf |
|---|---|---|---|---|
| 0 | 10 | DEPART | Güney yönünde ilerleyin | ŞÜPHELİ |
| 10 | 44 | TURN_LEFT | Emekli Sandığı Genel Md. Eğitim ve Dinlenme Tesisi yönünde sola dönün | ŞÜPHELİ |
| 54 | 20 | TURN_RIGHT | Emekli Sandığı Genel Md. Eğitim ve Dinlenme Tesisi yönünde sağa dönün | ŞÜPHELİ |
| 74 | 35 | TURN_LEFT | Emekli Sandığı Genel Md. Eğitim ve Dinlenme Tesisi yönünde sola dönün | ŞÜPHELİ |
| 109 | 68 | TURN_RIGHT | Emekli Sandığı Genel Md. Eğitim ve Dinlenme Tesisi yönünde sağa dönün | ŞÜPHELİ |
| 177 | 96 | TURN_SHARP_LEFT | Seda Sk. yönünde tam sola dönün | SOKAK |
| 273 | 348 | TURN_LEFT | Ahmet Taner Kışlalı Cd. yönünde sola dönün | CADDE |
| 621 | 334 | TURN_RIGHT | Mithatpaşa Cd. yönünde sağa dönün | CADDE |
| 955 | 148 | ROUNDABOUT_RIGHT | Döner kavşaktan Çevreyolu/Şehir Merkezi/Havalimanı/Fuarizmir/Ankara/İstanbul/Feribot yönündeki F.Altay rampasına doğru 2. çıkışa girin | **YASAK** |
| 1103 | 4963 | TURN_RIGHT | Çatalın sağından devam edin, Balçova/Konak/Çevreyolu tabelalarını takip edin ve O-32/D300/E881 üzerine çıkın | **YASAK** |
| 6066 | 882 | STRAIGHT | konak/Feribot/O-32 çıkışına girin | **YASAK** |
| 6948 | 592 | NAME_CHANGE | Mustafa Kemal Atatürk Blv. yönünde devam edin | CADDE |
| 7540 | 5693 | TURN_RIGHT | Mustafa Kemal Sahil Blv. yönünde sağa dönün | CADDE |
| 13233 | 121 | RAMP_RIGHT | Atatürk Kültür Merk/Devlet Tiyatrosu çıkışına girin | **YASAK** |
| 13354 | 106 | RAMP_LEFT | Halil Rıfat Paşa Cd. yönündeki rampaya doğru sola yönelin | **YASAK** |
| 13460 | 112 | TURN_SLIGHT_RIGHT | Halil Rıfat Paşa Cd. yönünde hafif sağa dönün | CADDE |
| 13572 | 137 | STRAIGHT | Birleşmiş Milletler Cd. yönünde dümdüz ilerleyin | CADDE |
| 13709 | 97 | TURN_LEFT | Halil Rıfat Paşa Cd. yönünde sola dönün | CADDE |
| 13806 | 121 | TURN_RIGHT | 451. Sk. yönünde sağa dönün | SOKAK |
| 13927 | 55 | TURN_LEFT | 452. Sk. yönünde sola dönün | SOKAK |
| 13982 | 62 | TURN_LEFT | 452. Sk. boyunca ilerlemek için sola dönün | SOKAK |
| 14044 | 294 | TURN_RIGHT | 846. Sk. yönünde sağa dönün | SOKAK |
| 14338 | 117 | TURN_LEFT | Anafartalar Cd. yönünde sola dönün | CADDE |
| 14455 | 24 | NAME_CHANGE | İzmir Valiliği İç yolu yönünde devam edin | ŞÜPHELİ |

## Güzelbahçe → Bayraklı

| m | uzunluk | manevra | talimat | sınıf |
|---|---|---|---|---|
| 0 | 1356 | DEPART | Ali İhsan Gedik Cd. yönünden Müzeyyen Senar Cd. konumuna doğru Batı yönünde ilerleyin | CADDE |
| 1356 | 671 | TURN_RIGHT | İzmir-Seferihisar Yolu/D300 yönünde sağa dönün | DURAK |
| 2027 | 1279 | UTURN_LEFT | U dönüşü yapın | ŞÜPHELİ |
| 3306 | 270 | ROUNDABOUT_RIGHT | Döner kavşaktan İzmir/Çeşme yönündeki O-32/E881 rampasına doğru 1. çıkışa girin | **YASAK** |
| 3576 | 414 | STRAIGHT | Narlıdere/İzmir yönündeki rampaya girin | **YASAK** |
| 3990 | 17132 | MERGE | O-32/E881 girin | **YASAK** |
| 21122 | 882 | STRAIGHT | konak/Feribot/O-32 çıkışına girin | **YASAK** |
| 22004 | 592 | NAME_CHANGE | Mustafa Kemal Atatürk Blv. yönünde devam edin | CADDE |
| 22596 | 6562 | TURN_RIGHT | Mustafa Kemal Sahil Blv. yönünde sağa dönün | CADDE |
| 29158 | 1024 | TURN_RIGHT | Fevzi Paşa Blv yönünde sağa dönün | CADDE |
| 30182 | 46 | TURN_SLIGHT_LEFT | Anafartalar Cd. yönünde hafif sola dönün | CADDE |
| 30228 | 83 | TURN_LEFT | Anafartalar Cd. boyunca ilerlemek için sola dönün | CADDE |
| 30311 | 1128 | ROUNDABOUT_RIGHT | 9 Eylül Meydanı döner kavşağından Mürsel Paşa Blv/Sivrihisar - Afyon - İzmir Yolu yönündeki 1. çıkışa girin | DURAK |
| 31439 | 2152 | MERGE | Isparta - İzmir Yolu/Mürselpaşa Blv/Sivrihisar - Afyon - İzmir Yolu/D300/D550 girin | DURAK |
| 33591 | 1988 | TURN_RIGHT | Mürselpaşa Blv/D550 üzerinde devam etmek için sağdan ilerleyin, Karşıyaka/Çanakkale/Bayraklı/Smyrna tabelalarını takip edin | DURAK |
| 35579 | 233 | RAMP_RIGHT | 1597/1. Sk çıkışına girin | **YASAK** |
| 35812 | 508 | NAME_CHANGE | 1597/1. Sk hafif sağa döner ve Nursultan Nazarbayev Cd başlar | CADDE |
| 36320 | 95 | ROUNDABOUT_RIGHT | Smyrna Meydanı döner kavşağından 1912. Sk. yönündeki 3. çıkışa girin | CADDE |
| 36415 | 211 | TURN_SLIGHT_LEFT | Nursultan Nazarbayev Cd yönünde hafif sola dönün | CADDE |
| 36626 | 275 | TURN_LEFT | Nursultan Nazarbayev Cd üzerinde kalmak için soldan ilerleyin | CADDE |
| 36901 | 306 | STRAIGHT | Liman/Konak/Havalimanıt/Aydın yönündeki rampaya girin | **YASAK** |
| 37207 | 1788 | MERGE | Mürselpaşa Blv/D550 girin | DURAK |
| 38995 | 80 | TURN_RIGHT | Sağa dönün | ŞÜPHELİ |
| 39075 | 215 | TURN_RIGHT | Sağa dönün | ŞÜPHELİ |
| 39290 | 880 | TURN_RIGHT | Sağa dönün | ŞÜPHELİ |

## Gaziemir → Konak

| m | uzunluk | manevra | talimat | sınıf |
|---|---|---|---|---|
| 0 | 275 | DEPART | Güney yönünde ilerleyin | ŞÜPHELİ |
| 275 | 301 | TURN_RIGHT | Sağa dönün | ŞÜPHELİ |
| 576 | 163 | TURN_LEFT | Hava Eğitim Yolu Sk. yönünde sola dönün | SOKAK |
| 739 | 778 | TURN_RIGHT | Hava Eğitim Yolu Sk. yönünde sağa dönün | SOKAK |
| 1517 | 295 | TURN_RIGHT | Akçay Cd./D550 yönünde sağa dönün | CADDE |
| 1812 | 1247 | STRAIGHT | Akçay Cd./D550 boyunca ilerlemek için düz devam edin | CADDE |
| 3059 | 6923 | STRAIGHT | Akçay Cd./D550 boyunca ilerlemek için düz devam edin | ŞÜPHELİ |
| 9982 | 912 | STRAIGHT | Yeşillik Cd./D300/D550 yönünde dümdüz ilerleyin | CADDE |
| 10894 | 214 | RAMP_RIGHT | Buca çıkışına girin | **YASAK** |
| 11108 | 2280 | ROUNDABOUT_RIGHT | Döner kavşaktan Konak Tüneli yönündeki 3. çıkışa girin | **YASAK** |
| 13388 | 109 | RAMP_RIGHT | Halil Rıfat Paşa Cd. çıkışına girin | **YASAK** |
| 13497 | 181 | TURN_LEFT | Soldan devam edin | ŞÜPHELİ |
| 13678 | 106 | RAMP_LEFT | Halil Rıfat Paşa Cd. yönündeki rampaya doğru sola yönelin | **YASAK** |
| 13784 | 112 | TURN_SLIGHT_RIGHT | Halil Rıfat Paşa Cd. yönünde hafif sağa dönün | CADDE |
| 13896 | 137 | STRAIGHT | Birleşmiş Milletler Cd. yönünde dümdüz ilerleyin | CADDE |
| 14033 | 97 | TURN_LEFT | Halil Rıfat Paşa Cd. yönünde sola dönün | CADDE |
| 14130 | 121 | TURN_RIGHT | 451. Sk. yönünde sağa dönün | SOKAK |
| 14251 | 55 | TURN_LEFT | 452. Sk. yönünde sola dönün | SOKAK |
| 14306 | 62 | TURN_LEFT | 452. Sk. boyunca ilerlemek için sola dönün | SOKAK |
| 14368 | 294 | TURN_RIGHT | 846. Sk. yönünde sağa dönün | SOKAK |
| 14662 | 117 | TURN_LEFT | Anafartalar Cd. yönünde sola dönün | CADDE |
| 14779 | 24 | NAME_CHANGE | İzmir Valiliği İç yolu yönünde devam edin | ŞÜPHELİ |

## Havalimanı → Alsancak Gar

| m | uzunluk | manevra | talimat | sınıf |
|---|---|---|---|---|
| 0 | 223 | DEPART | Güney yönünde ilerleyin | ŞÜPHELİ |
| 223 | 232 | TURN_RIGHT | Sağa dönün | ŞÜPHELİ |
| 455 | 171 | TURN_RIGHT | Sağa dönün | ŞÜPHELİ |
| 626 | 1023 | STRAIGHT | Dümdüz ilerleyin | ŞÜPHELİ |
| 1649 | 1611 | TURN_LEFT | Sola dönün | ŞÜPHELİ |
| 3260 | 594 | TURN_LEFT | Sola dönün | ŞÜPHELİ |
| 3854 | 17 | TURN_RIGHT | Kısık Köyü yönünde sağa dönün | ŞÜPHELİ |
| 3871 | 8022 | TURN_RIGHT | Menderes-İzmir-Aydın Yolu/D550 yönünde sağa dönün | DURAK |
| 11893 | 1447 | TURN_LEFT | Akçay Cd./D550 üzerinde devam etmek için soldan ilerleyin | CADDE |
| 13340 | 1247 | STRAIGHT | Akçay Cd./D550 boyunca ilerlemek için düz devam edin | CADDE |
| 14587 | 6923 | STRAIGHT | Akçay Cd./D550 boyunca ilerlemek için düz devam edin | ŞÜPHELİ |
| 21510 | 912 | STRAIGHT | Yeşillik Cd./D300/D550 yönünde dümdüz ilerleyin | CADDE |
| 22422 | 4767 | TURN_LEFT | Yeşildere Cd./D300/D550 üzerinde devam etmek için soldan ilerleyin | DURAK |
| 27189 | 380 | RAMP_RIGHT | Liman/Alsancak/Stadyum çıkışına girin | **YASAK** |
| 27569 | 65 | MERGE | Şehitler Cd. girin | CADDE |
| 27634 | 184 | STRAIGHT | Liman/Alsancak/Çınarlı çıkışına girin | **YASAK** |
| 27818 | 301 | ROUNDABOUT_RIGHT | Döner kavşaktan Liman/Alsancak yönündeki Halkapınar Kavşağı rampasına doğru 2. çıkışa girin | **YASAK** |
| 28119 | 349 | STRAIGHT | Liman/Alsancak yönündeki rampaya girin | **YASAK** |
| 28468 | 650 | TURN_SLIGHT_LEFT | Halkapınar Kavşağı yönünde hafif sola dönün | ŞÜPHELİ |
| 29118 | 850 | NAME_CHANGE | Liman Cd. yönünde devam edin | CADDE |
| 29968 | 176 | STRAIGHT | Atatürk Cd. yönünde dümdüz ilerleyin | CADDE |
| 30144 | 59 | TURN_RIGHT | 1462. Sk. yönünde sağa dönün | SOKAK |
| 30203 | 39 | TURN_RIGHT | 1458. Sk. yönünde sağa dönün | SOKAK |
| 30242 | 70 | TURN_LEFT | 1463. Sk. yönünde sola dönün | SOKAK |

## Torbalı → Bornova Metro

| m | uzunluk | manevra | talimat | sınıf |
|---|---|---|---|---|
| 0 | 73 | DEPART | 3076. Sk. yönünden 3115. Sk. konumuna doğru Kuzey yönünde ilerleyin | SOKAK |
| 73 | 56 | TURN_RIGHT | 3115. Sk. yönünde sağa dönün | SOKAK |
| 129 | 382 | TURN_LEFT | Torbalı Cd. yönünde sola dönün | CADDE |
| 511 | 83 | TURN_RIGHT | 5601. Sk. yönünde sağa dönün | SOKAK |
| 594 | 143 | TURN_RIGHT | 5625. Sk. yönünde sağa dönün | SOKAK |
| 737 | 401 | TURN_RIGHT | 5572. Sk. yönünde sağa dönün | SOKAK |
| 1138 | 84 | TURN_RIGHT | 5645. Sk. yönünde sağa dönün | SOKAK |
| 1222 | 1847 | TURN_RIGHT | İzmir Aydın Cd./D550 yönünde sağa dönün | CADDE |
| 3069 | 2338 | ROUNDABOUT_RIGHT | Döner kavşaktan 2. çıkışa girin ve İzmir Aydın Cd./D550 boyunca ilerleyin | CADDE |
| 5407 | 967 | RAMP_RIGHT | İzmir-Aydın Otoyolu Torbalı Bağlantısı yönündeki rampaya girin | **YASAK** |
| 6374 | 2683 | NAME_CHANGE | İzmir-Aydın Otoyolu Torbalı Bağlantısı yönünde devam edin | **YASAK** |
| 9057 | 616 | ROUNDABOUT_RIGHT | Döner kavşaktan 2. çıkışa girin ve İzmir-Aydın Otoyolu Torbalı Bağlantısı boyunca ilerleyin | **YASAK** |
| 9673 | 36160 | RAMP_RIGHT | Isparta - İzmir Yolu/E87 girmek için hafif sağa dönün | **YASAK** |
| 45833 | 259 | RAMP_RIGHT | Ege Üni. Hastanesi çıkışına girin | **YASAK** |
| 46092 | 282 | MERGE | Sanayi Cd. girin | CADDE |
| 46374 | 141 | NAME_CHANGE | Üniversite Cd. yönünde devam edin | CADDE |
| 46515 | 87 | TURN_RIGHT | Üniversite Cd. üzerinde kalmak için sağdan ilerleyin | CADDE |
| 46602 | 44 | TURN_LEFT | Üniversite Cd. boyunca ilerlemek için sola dönün | CADDE |
| 46646 | 198 | ROUNDABOUT_RIGHT | Döner kavşaktan Süvari Sokağı yönündeki 2. çıkışa girin | SOKAK |
| 46844 | 189 | STRAIGHT | 169. Sk. yönünde dümdüz ilerleyin | SOKAK |
| 47033 | 74 | TURN_LEFT | Zafer Cd. yönünde sola dönün | CADDE |
| 47107 | 315 | TURN_RIGHT | Süvari Cd. yönünde sağa dönün | CADDE |
| 47422 | 182 | TURN_RIGHT | 156. Sk. yönünde sağa dönün | SOKAK |

## Kemalpaşa OSB → Bornova Metro

| m | uzunluk | manevra | talimat | sınıf |
|---|---|---|---|---|
| 0 | 781 | DEPART | Doğu yönünde ilerleyin | ŞÜPHELİ |
| 781 | 254 | NAME_CHANGE | Kemalpaşa Asfaltı 4. Çıkmaz Sk. yönünde devam edin | SOKAK |
| 1035 | 342 | NAME_CHANGE | Kemalpaşa Asfaltı 4. Çıkmaz Sk. hafif sağa döner ve Kemalpaşa Çk. Sk. başlar | SOKAK |
| 1377 | 334 | TURN_LEFT | Mopak Meslek Lisesi Cd. yönünde sola dönün | CADDE |
| 1711 | 2011 | NAME_CHANGE | Ulucak Kemal Paşa Cd. yönünde devam edin | CADDE |
| 3722 | 10076 | MERGE | Afyon - İzmir Yolu/Ankara Asfaltı Cd./Sivrihisar - Afyon - İzmir Yolu/D300/E96 girin | DURAK |
| 13798 | 529 | RAMP_RIGHT | Bornova/Manisa/İstanbul/E. Ü. Hastanesi çıkışına girin | **YASAK** |
| 14327 | 1089 | ROUNDABOUT_RIGHT | Döner kavşaktan 3. çıkışa girin | ŞÜPHELİ |
| 15416 | 164 | TURN_RIGHT | Fevzi Çakmak Cd. yönünde sağa dönün | CADDE |
| 15580 | 34 | TURN_LEFT | 162. Sk. yönünde sola dönün | SOKAK |
| 15614 | 263 | TURN_SLIGHT_RIGHT | 159. Sk. yönünde hafif sağa dönün | SOKAK |
| 15877 | 103 | TURN_RIGHT | Süvari Cd. yönünde sağa dönün | CADDE |
| 15980 | 182 | TURN_RIGHT | 156. Sk. yönünde sağa dönün | SOKAK |

## Otogar → Konak

| m | uzunluk | manevra | talimat | sınıf |
|---|---|---|---|---|
| 0 | 83 | DEPART | Ege Endüstri İç Yolu yönünden Kemalpaşa Cd. konumuna doğru Kuzey yönünde ilerleyin | ŞÜPHELİ |
| 83 | 660 | TURN_RIGHT | Kemalpaşa Cd. yönünde sağa dönün | CADDE |
| 743 | 616 | ROUNDABOUT_RIGHT | Döner kavşaktan Pınar Cd. yönündeki 3. çıkışa girin | CADDE |
| 1359 | 223 | NAME_CHANGE | Okul Sk. yönünde devam edin | SOKAK |
| 1582 | 210 | TURN_RIGHT | 1605. Sk. yönünde sağa dönün | SOKAK |
| 1792 | 51 | NAME_CHANGE | 1605. Sk. hafif sağa döner ve 1610. Sk. başlar | SOKAK |
| 1843 | 663 | TURN_LEFT | 1607. Sk. yönünde sola dönün | SOKAK |
| 2506 | 551 | ROUNDABOUT_RIGHT | Döner kavşaktan 1410. Sk. yönündeki 2. çıkışa girin | SOKAK |
| 3057 | 670 | ROUNDABOUT_RIGHT | Döner kavşaktan Ankara Cd. Yanyolu yönündeki 3. çıkışa girin | CADDE |
| 3727 | 18 | TURN_SLIGHT_LEFT | Ankara Cd./Sivrihisar - Afyon - İzmir Yolu/D300/E96 yönünde hafif sola yönelin (Bornova/Manisa/İzmir (Konak) işaretleri) | DURAK |
| 3745 | 8921 | MERGE | Ankara Cd./Sivrihisar - Afyon - İzmir Yolu/D300/E96 girin | DURAK |
| 12666 | 1896 | TURN_LEFT | Isparta - İzmir Yolu/Mürselpaşa Blv/Sivrihisar - Afyon - İzmir Yolu/D300/D550 üzerinde devam etmek için soldan ilerleyin | DURAK |
| 14562 | 276 | RAMP_RIGHT | Basmane/Şehir Merkezi çıkışına girin | **YASAK** |
| 14838 | 661 | STRAIGHT | Isparta - İzmir Yolu/Mürsel Paşa Blv/Sivrihisar - Afyon - İzmir Yolu yönünde dümdüz ilerleyin | DURAK |
| 15499 | 512 | ROUNDABOUT_RIGHT | 9 Eylül Meydanı döner kavşağından Gazi Blv. yönündeki 5. çıkışa girin | CADDE |
| 16011 | 424 | TURN_LEFT | Gazi Osman Paşa Blv. yönünde sola dönün | CADDE |
| 16435 | 231 | NAME_CHANGE | Eşrefpaşa Cd. yönünde devam edin | CADDE |
| 16666 | 116 | TURN_RIGHT | 920. Sk. yönünde sağa dönün | SOKAK |
| 16782 | 43 | TURN_LEFT | 920. Sk. boyunca ilerlemek için sola dönün | SOKAK |
| 16825 | 130 | TURN_RIGHT | 920. Sk. boyunca ilerlemek için sağa dönün | SOKAK |
| 16955 | 279 | TURN_LEFT | Anafartalar Cd. yönünde sola dönün | CADDE |
| 17234 | 213 | TURN_LEFT | Anafartalar Cd. boyunca ilerlemek için sola dönün | CADDE |
| 17447 | 24 | NAME_CHANGE | İzmir Valiliği İç yolu yönünde devam edin | ŞÜPHELİ |

## Balçova → Bostanlı

| m | uzunluk | manevra | talimat | sınıf |
|---|---|---|---|---|
| 0 | 15 | DEPART | Yeşil Cami Sk. yönünden İrim Sk. konumuna doğru Batı yönünde ilerleyin | SOKAK |
| 15 | 163 | TURN_RIGHT | İrim Sk. yönünde sağa dönün | SOKAK |
| 178 | 63 | TURN_RIGHT | Sarmaşık Cd. yönünde sağa dönün | CADDE |
| 241 | 11 | TURN_LEFT | Çağatay Sk. yönünde sola dönün | SOKAK |
| 252 | 146 | TURN_RIGHT | Sarmaşık Cd. yönünde sağa dönün | CADDE |
| 398 | 309 | ROUNDABOUT_RIGHT | Döner kavşaktan 3. çıkışa girin ve Sarmaşık Cd. boyunca ilerleyin | CADDE |
| 707 | 150 | MERGE | Mithatpaşa Cd. Yanyolu girin | CADDE |
| 857 | 839 | TURN_LEFT | Mithatpaşa Cd. üzerinde devam etmek için soldan ilerleyin | CADDE |
| 1696 | 196 | TURN_RIGHT | Mithatpaşa Cd. üzerinde kalmak için sağdan ilerleyin | CADDE |
| 1892 | 79 | TURN_LEFT | Ay Sk. yönünde sola dönün | SOKAK |
| 1971 | 500 | STRAIGHT | Ay Sk. boyunca ilerlemek için düz devam edin | SOKAK |
| 2471 | 348 | ROUNDABOUT_RIGHT | Döner kavşakta, Ş. B. Ali Resmi Tufan Cd. üzerinden düz devam edin | CADDE |
| 2819 | 6526 | NAME_CHANGE | Ş. B. Ali Resmi Tufan Cd. sağa döner ve Mustafa Kemal Sahil Blv. başlar | CADDE |
| 9345 | 1024 | TURN_RIGHT | Fevzi Paşa Blv yönünde sağa dönün | CADDE |
| 10369 | 46 | TURN_SLIGHT_LEFT | Anafartalar Cd. yönünde hafif sola dönün | CADDE |
| 10415 | 83 | TURN_LEFT | Anafartalar Cd. boyunca ilerlemek için sola dönün | CADDE |
| 10498 | 1128 | ROUNDABOUT_RIGHT | 9 Eylül Meydanı döner kavşağından Mürsel Paşa Blv/Sivrihisar - Afyon - İzmir Yolu yönündeki 1. çıkışa girin | DURAK |
| 11626 | 2152 | MERGE | Isparta - İzmir Yolu/Mürselpaşa Blv/Sivrihisar - Afyon - İzmir Yolu/D300/D550 girin | DURAK |
| 13778 | 7718 | TURN_RIGHT | Mürselpaşa Blv/D550 üzerinde devam etmek için sağdan ilerleyin, Karşıyaka/Çanakkale/Bayraklı/Smyrna tabelalarını takip edin | DURAK |
| 21496 | 215 | RAMP_RIGHT | Karşıyaka/Feribot çıkışına girin | **YASAK** |
| 21711 | 109 | MERGE | 6065. Sk./Girne Blv girin | CADDE |
| 21820 | 1292 | STRAIGHT | Girne Blv yönünde dümdüz ilerleyin | CADDE |
| 23112 | 530 | TURN_RIGHT | 1671. Sk. yönünde sağa dönün | SOKAK |
| 23642 | 396 | TURN_LEFT | Şehitler Blv yönünde sola dönün | CADDE |
| 24038 | 346 | TURN_RIGHT | 1735. Sk. yönünde sağa dönün | SOKAK |

## Menemen → Çiğli AOSB

| m | uzunluk | manevra | talimat | sınıf |
|---|---|---|---|---|
| 0 | 34 | DEPART | Kumru Çk. yönünden Kumru Sk. konumuna doğru Kuzey yönünde ilerleyin | SOKAK |
| 34 | 219 | TURN_RIGHT | Kumru Sk. yönünde sağa dönün | SOKAK |
| 253 | 164 | TURN_RIGHT | Atatürk Cd. yönünde sağa dönün | CADDE |
| 417 | 265 | NAME_CHANGE | Altuğ Karaburun Cd. yönünde devam edin | CADDE |
| 682 | 112 | TURN_LEFT | İzmir-Çanakkale Yolu/D550 yönünde sola dönün | DURAK |
| 794 | 403 | MERGE | İzmir-Çanakkale Yolu/D550 girin | DURAK |
| 1197 | 3773 | TURN_LEFT | İzmir-Çanakkale Yolu/D550 üzerinde kalmak için soldan ilerleyin | DURAK |
| 4970 | 502 | RAMP_RIGHT | Seyrek/Çeşme yönündeki rampaya girin | **YASAK** |
| 5472 | 9739 | MERGE | İzmir Çevre Yolu/O-30/E87 girin | **YASAK** |
| 15211 | 321 | RAMP_RIGHT | A.O.S.B./Çiğli çıkışına girin | **YASAK** |
| 15532 | 765 | MERGE | Eski Havaalanı Cd. girin | CADDE |
| 16297 | 28 | TURN_SLIGHT_LEFT | Eski Havaalanı Cd. boyunca ilerlemek için hafif sola yönelin | CADDE |
| 16325 | 352 | ROUNDABOUT_RIGHT | Döner kavşaktan Mustafa Kemal Atatürk Blv. yönündeki 2. çıkışa girin | CADDE |
| 16677 | 628 | TURN_LEFT | 10035. Sk. yönünde sola dönün | SOKAK |
| 17305 | 348 | TURN_RIGHT | 10039. Sk. yönünde sağa dönün | SOKAK |

## Gaziemir → Buca Koop

| m | uzunluk | manevra | talimat | sınıf |
|---|---|---|---|---|
| 0 | 275 | DEPART | Güney yönünde ilerleyin | ŞÜPHELİ |
| 275 | 301 | TURN_RIGHT | Sağa dönün | ŞÜPHELİ |
| 576 | 163 | TURN_LEFT | Hava Eğitim Yolu Sk. yönünde sola dönün | SOKAK |
| 739 | 778 | TURN_RIGHT | Hava Eğitim Yolu Sk. yönünde sağa dönün | SOKAK |
| 1517 | 295 | TURN_RIGHT | Akçay Cd./D550 yönünde sağa dönün | CADDE |
| 1812 | 1247 | STRAIGHT | Akçay Cd./D550 boyunca ilerlemek için düz devam edin | CADDE |
| 3059 | 1060 | STRAIGHT | Akçay Cd./D550 boyunca ilerlemek için düz devam edin | CADDE |
| 4119 | 4902 | RAMP_RIGHT | Ankara/İstanbul/Çanakkale yönündeki rampadan İzmir Çevre Yolu/O-30/E881  girin | **YASAK** |
| 9021 | 401 | RAMP_RIGHT | Buca (Bati) çıkışına girin | **YASAK** |
| 9422 | 1633 | ROUNDABOUT_RIGHT | Döner kavşaktan 206/5. Sk. yönündeki 3. çıkışa girin | SOKAK |
| 11055 | 15 | TURN_SLIGHT_LEFT | Hoca Ahmet Yesevi Cd. yönünde hafif sola dönün | CADDE |
| 11070 | 472 | TURN_SLIGHT_RIGHT | 220. Sk. yönünde hafif sağa dönün | SOKAK |
| 11542 | 129 | ROUNDABOUT_RIGHT | Döner kavşaktan Özmen Cd. yönündeki 3. çıkışa girin | CADDE |
| 11671 | 218 | TURN_RIGHT | 83. Sk. yönünde sağa dönün | SOKAK |
| 11889 | 221 | TURN_RIGHT | 74. Sk. yönünde sağa dönün | SOKAK |
| 12110 | 151 | TURN_LEFT | 79. Sk. yönünde sola dönün | SOKAK |
| 12261 | 7 | TURN_RIGHT | Sağa dönün | ŞÜPHELİ |

## Bayraklı → Mavişehir

| m | uzunluk | manevra | talimat | sınıf |
|---|---|---|---|---|
| 0 | 880 | DEPART | Batı yönünde ilerleyin | ŞÜPHELİ |
| 880 | 215 | TURN_LEFT | Sola dönün | ŞÜPHELİ |
| 1095 | 29 | TURN_RIGHT | Mürselpaşa Blv/D550 yönünde sağa dönün | DURAK |
| 1124 | 659 | MERGE | Mürselpaşa Blv/D550 girin | DURAK |
| 1783 | 383 | RAMP_RIGHT | Stadyum/1. Sanayi çıkışına girin | **YASAK** |
| 2166 | 163 | STRAIGHT | Halkapınar Kavşağı yönündeki rampaya girin | **YASAK** |
| 2329 | 704 | TURN_SLIGHT_LEFT | Hafif sola yönelin | ŞÜPHELİ |
| 3033 | 342 | MERGE | Isparta - İzmir Yolu/Mürselpaşa Blv/Sivrihisar - Afyon - İzmir Yolu/D300/D550 girin | DURAK |
| 3375 | 10854 | TURN_RIGHT | Mürselpaşa Blv/D550 üzerinde devam etmek için sağdan ilerleyin, Karşıyaka/Çanakkale/Bayraklı/Smyrna tabelalarını takip edin | DURAK |
| 14229 | 1420 | RAMP_RIGHT | Mavişehir/Atatürk Org. San./Sasalı yönünde İzmir Çevre Yolu/O-30/E87 girmek için hafif sağa yönelin | **YASAK** |
| 15649 | 203 | RAMP_RIGHT | Mavişehir/Bostanlı/K.Çiğli yönündeki 18-Mavişehir çıkışına girin | **YASAK** |
| 15852 | 438 | MERGE | Mavisehir-Bostanli-Karsiyaka Çıkışı-K17 girin | ŞÜPHELİ |
| 16290 | 220 | RAMP_RIGHT | Mavişehir/Bostanlı yönündeki rampaya girin | **YASAK** |
| 16510 | 696 | MERGE | Caher Dudayev Blv girin | CADDE |
| 17206 | 232 | NAME_CHANGE | Nevzat Çobanoğlu Blv yönünde devam edin | CADDE |
| 17438 | 206 | TURN_SLIGHT_RIGHT | 2041/3. Sk. yönünde hafif sağa dönün | SOKAK |
| 17644 | 1061 | ROUNDABOUT_RIGHT | Döner kavşaktan Aziz Nesin Blv. yönündeki 3. çıkışa girin | CADDE |
| 18705 | 66 | TURN_LEFT | Sola dönün | ŞÜPHELİ |

## Konak → Karşıyaka Çarşı

| m | uzunluk | manevra | talimat | sınıf |
|---|---|---|---|---|
| 0 | 24 | DEPART | İzmir Valiliği İç yolu yönünden Cumhuriyet Blv konumuna doğru Doğu yönünde ilerleyin | ŞÜPHELİ |
| 24 | 213 | NAME_CHANGE | Anafartalar Cd. yönünde devam edin | CADDE |
| 237 | 169 | TURN_LEFT | 853. Sk. yönünde sola dönün | SOKAK |
| 406 | 233 | TURN_LEFT | Mücibur Rahman Sokağı yönünde sola dönün | SOKAK |
| 639 | 345 | TURN_RIGHT | Cumhuriyet Blv/Mustafa Kemal Sahil Blv. yönünde sağa dönün | CADDE |
| 984 | 1024 | TURN_RIGHT | Fevzi Paşa Blv yönünde sağa dönün | CADDE |
| 2008 | 46 | TURN_SLIGHT_LEFT | Anafartalar Cd. yönünde hafif sola dönün | CADDE |
| 2054 | 83 | TURN_LEFT | Anafartalar Cd. boyunca ilerlemek için sola dönün | CADDE |
| 2137 | 1128 | ROUNDABOUT_RIGHT | 9 Eylül Meydanı döner kavşağından Mürsel Paşa Blv/Sivrihisar - Afyon - İzmir Yolu yönündeki 1. çıkışa girin | DURAK |
| 3265 | 2152 | MERGE | Isparta - İzmir Yolu/Mürselpaşa Blv/Sivrihisar - Afyon - İzmir Yolu/D300/D550 girin | DURAK |
| 5417 | 7718 | TURN_RIGHT | Mürselpaşa Blv/D550 üzerinde devam etmek için sağdan ilerleyin, Karşıyaka/Çanakkale/Bayraklı/Smyrna tabelalarını takip edin | DURAK |
| 13135 | 215 | RAMP_RIGHT | Karşıyaka/Feribot çıkışına girin | **YASAK** |
| 13350 | 109 | MERGE | 6065. Sk./Girne Blv girin | CADDE |
| 13459 | 207 | RAMP_RIGHT | Konak yönündeki rampaya doğru sağa yönelin | **YASAK** |
| 13666 | 94 | MERGE | Anadolu Cd./D550 girin | ŞÜPHELİ |
| 13760 | 382 | STRAIGHT | Anadolu Cd./D550 boyunca ilerlemek için düz devam edin | CADDE |
| 14142 | 121 | TURN_RIGHT | 1830/2. Sk. yönünde sağa dönün | SOKAK |
| 14263 | 898 | ROUNDABOUT_RIGHT | Döner kavşaktan Doç. Dr. Bahriye Üçok Blv. yönündeki 2. çıkışa girin | CADDE |
| 15161 | 107 | ROUNDABOUT_RIGHT | Döner kavşaktan 4. çıkışa girin ve Doç. Dr. Bahriye Üçok Blv. boyunca ilerleyin | CADDE |

## Fuar → Ege Üni

| m | uzunluk | manevra | talimat | sınıf |
|---|---|---|---|---|
| 0 | 88 | DEPART | Bozkurt Cd. yönünde Güney ilerleyin | CADDE |
| 88 | 122 | TURN_RIGHT | Bozkurt Cd. yönünde sağa dönün | CADDE |
| 210 | 744 | TURN_LEFT | Mürsel Paşa Blv/Sivrihisar - Afyon - İzmir Yolu yönünde sola dönün | DURAK |
| 954 | 2152 | MERGE | Isparta - İzmir Yolu/Mürselpaşa Blv/Sivrihisar - Afyon - İzmir Yolu/D300/D550 girin | DURAK |
| 3106 | 5134 | TURN_SLIGHT_LEFT | Ankara Asfatli/Isparta - İzmir Yolu/Sivrihisar - Afyon - İzmir Yolu/İstanbul - İzmir Otoyolu/D300 yönünde hafif sola dönün | **YASAK** |
| 8240 | 57 | TURN_RIGHT | Ankara Cd./Sivrihisar - Afyon - İzmir Yolu/İstanbul - İzmir Otoyolu/D300/E96 üzerinde devam etmek için sağdan ilerleyin | **YASAK** |
| 8297 | 346 | RAMP_RIGHT | Bornova çıkışına girin | **YASAK** |
| 8643 | 320 | ROUNDABOUT_RIGHT | Döner kavşaktan Ege Ünv. yönündeki 1. çıkışa girin | ŞÜPHELİ |
| 8963 | 322 | STRAIGHT | Ege Ünv. boyunca ilerlemek için düz devam edin | ŞÜPHELİ |
