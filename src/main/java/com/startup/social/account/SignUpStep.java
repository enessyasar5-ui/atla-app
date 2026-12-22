package com.startup.social.account;

import com.startup.social.dto.AuthRegisterRequestDTO;
import com.startup.social.entity.User;

/** Kayıt sırasında yapacak işi olan modül bunu uygular. Kayıtla aynı işlemde çalışır: biri olmazsa hesap da açılmaz. */
public interface SignUpStep {

    /** Hesap açılmadan önce; kaydı durdurmak için hata fırlatır. */
    default void check(AuthRegisterRequestDTO request) {
    }

    void signedUp(User user, AuthRegisterRequestDTO request);
}
