package com.startup.social.account;

/**
 * Kişisel veri tutan her modül bunu uygular. "Verimi indir" ve "hesabımı sil" bütün uygulayanları kendisi bulur;
 * yeni bir tablo kişi verisi tutuyorsa yalnızca kendi modülünde bir sınıf yazmak yeter.
 */
public interface PersonalData {

    /** İndirilen dosyadaki başlık. */
    String name();

    /** Bu modülün kişi hakkında bildikleri; bir şey yoksa null. Başkasının kişisel verisi eklenmez. */
    Object export(Long userId);

    /** Kişiyi tanıtan her şeyi siler. Kalan kayıt kimseye bağlanamamalıdır. */
    void forget(Long userId);
}
