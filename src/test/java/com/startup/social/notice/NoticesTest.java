package com.startup.social.notice;

import com.startup.social.entity.User;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Kimse kimseye serbest metin gönderemez: haberin metni yalnız {@link Notices.Kind} içindedir. */
class NoticesTest {

    @Test
    void sendingTakesAKindAndNoText() {
        List<List<Class<?>>> ways = Arrays.stream(Notices.class.getMethods()).filter(method -> method.getReturnType() == void.class)
                .filter(method -> !method.getName().equals("markAllRead")).map(Method::getParameterTypes).map(List::of).toList();
        assertEquals(List.of(List.of(User.class, Notices.Kind.class)), ways);
    }
}
