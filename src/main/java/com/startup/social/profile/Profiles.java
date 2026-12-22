package com.startup.social.profile;

import com.startup.social.dto.DriverCommuteLocationRequestDTO;
import com.startup.social.dto.MeResponseDTO;
import com.startup.social.entity.User;

/** Kişinin kendi sayfası: kimlik, şirket, sürücülük ve aboneliğin tek görünümü. Kendi tablosu yoktur. */
public interface Profiles {

    MeResponseDTO of(User user);

    /** Bireysel ile şirket modu arasında geçiş; şirket modu etkin üyelik ister. */
    MeResponseDTO changeContext(User user, String context);

    /** Ev ve iş ayrı ayrı kaydedilebilir; gönderilmeyen olduğu gibi kalır. */
    MeResponseDTO saveCommute(User user, DriverCommuteLocationRequestDTO request);
}
