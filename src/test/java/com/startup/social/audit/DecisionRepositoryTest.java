package com.startup.social.audit;

import org.hibernate.annotations.Immutable;
import org.junit.jupiter.api.Test;
import org.springframework.data.repository.CrudRepository;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Karar kaydı yalnız eklenir. Silme ya da değiştirme yolu açılırsa burası kırılır. */
class DecisionRepositoryTest {

    @Test
    void thereIsNoWayToChangeOrDeleteALine() {
        assertFalse(CrudRepository.class.isAssignableFrom(DecisionRepository.class), "hazır silme metotları gelir");
        Set<String> methods = Arrays.stream(DecisionRepository.class.getMethods()).map(Method::getName).collect(Collectors.toSet());
        assertEquals(Set.of("save", "findTop100ByOrderByCreatedAtDescIdDesc"), methods);
        assertTrue(Decision.class.isAnnotationPresent(Immutable.class), "save, var olan satırı değiştirebilir hale gelir");
    }
}
