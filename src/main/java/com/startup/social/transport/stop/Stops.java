package com.startup.social.transport.stop;

import com.startup.social.dto.StopSuggestionRequestDTO;
import com.startup.social.dto.VirtualStopResponseDTO;
import com.startup.social.entity.CompanyMembership;
import com.startup.social.entity.ContextType;
import com.startup.social.entity.RouteOffer;
import com.startup.social.entity.User;
import com.startup.social.entity.VirtualStop;

import java.util.List;
import java.util.Optional;

/**
 * Duraklar: kim hangi durağı görür, haritadan seçilen nokta nasıl durağa dönüşür.
 * virtual_stops ve stop_suggestions tablolarının sahibi. Diğer ulaşım modülleri durağa yalnızca buradan ulaşır.
 */
public interface Stops {

    /** Ortak duraklar ve kişinin kendi noktaları. Başkasının seçtiği nokta (çoğu zaman evi) asla görünmez. */
    List<VirtualStopResponseDTO> list(ContextType context, User user);

    /** Yolcunun önerdiği nokta: öneri kaydı açılır ve hemen kullanılabilir geçici durak oluşur. */
    VirtualStop suggest(User user, StopSuggestionRequestDTO request);

    VirtualStopResponseDTO describe(VirtualStop stop);

    /** Ortak durak ya da kişinin kendi noktası. Başkasının noktası "bulunamadı" sayılır: numara deneyerek ev bulunmasın. */
    VirtualStop find(User user, Long stopId, String label);

    /** Rota ucu için durak; haritadan seçildiyse geçici durak olarak kaydedilir. */
    VirtualStop saveForRoute(User user, ContextType context, Optional<CompanyMembership> membership, StopChoice choice);

    /** {@link #saveForRoute} ile aynı kurallar, ama kaydetmeden (yol seçeneklerini gösterirken). */
    VirtualStop draftForRoute(User user, ContextType context, Optional<CompanyMembership> membership, StopChoice choice);

    /** Eşleşmede bulunan biniş/iniş noktasını o rotaya ait geçici durak yapar. */
    VirtualStop saveForRide(User user, RouteOffer route, String name, Double latitude, Double longitude);

    /** İki ucun yakınında olmayan ve kullanıcının görebildiği duraklar. */
    List<VirtualStop> between(ContextType context, Optional<CompanyMembership> membership, VirtualStop origin, VirtualStop destination);

    /** İki uç farklı mı ve kullanıcı bu durakları kullanabilir mi? Değilse hata fırlatır. */
    void checkPair(ContextType context, Optional<CompanyMembership> membership, VirtualStop origin, VirtualStop destination);

    static boolean same(VirtualStop left, VirtualStop right) {
        if (left == null || right == null) {
            return false;
        }
        if (left.getId() != null && right.getId() != null) {
            return left.getId().equals(right.getId());
        }
        return Math.abs(left.getLatitude() - right.getLatitude()) < 0.00001
                && Math.abs(left.getLongitude() - right.getLongitude()) < 0.00001;
    }
}
