package com.startup.social.account;

import com.startup.social.dto.AuthRegisterRequestDTO;

/** Kayıt ve giriş. */
public interface SignIn {

    void register(AuthRegisterRequestDTO request);

    /** @return oturum anahtarı (token) */
    String login(String email, String password, String clientIp);
}
