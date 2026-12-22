package com.startup.social.payment;

/**
 * Parası ödenen şey (etkinlik yeri, abonelik...). Her modül kendi ödemesini kendisi işler;
 * ödeme modülü onları tanımaz, yalnızca sırayla sorar. Yeni bir ücretli özellik için bu arayüzü uygulayan
 * bir sınıf yeterlidir.
 */
public interface PaymentTarget {

    /**
     * Bildirim bu modülün bir ödemesine aitse uygular. Ödeme satırını kilitleyerek okumalıdır.
     *
     * @return ödeme bu modülündü (sonuç değişmese bile true)
     */
    boolean apply(PaymentMessage message);
}
