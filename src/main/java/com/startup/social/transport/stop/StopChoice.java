package com.startup.social.transport.stop;

/**
 * Bir rota ucunun nasıl seçildiği: kayıtlı durak (stopId) ya da haritadan nokta.
 *
 * @param fallbackName kullanıcı ad vermediyse kullanılacak ad
 * @param label        hata mesajında geçen ad ("origin" / "destination")
 */
public record StopChoice(Long stopId, Double latitude, Double longitude, String name, String fallbackName, String label) {
}
