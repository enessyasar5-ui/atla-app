package com.startup.social.privacy;

import com.startup.social.account.Accounts;
import com.startup.social.account.PersonalData;
import com.startup.social.entity.User;
import com.startup.social.feature.safety.TripSafety;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PrivacyServiceTest {

    private final Accounts accounts = mock(Accounts.class);
    private final PersonalData first = mock(PersonalData.class);
    private final PersonalData second = mock(PersonalData.class);
    private final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);

    @Test
    void onePersonWhoCannotBeDeletedDoesNotStopTheOthersAndIsNotDeletedByHalf() {
        when(transactions.getTransaction(any())).thenAnswer(call -> new SimpleTransactionStatus());
        when(accounts.askedForDeletionBefore(any())).thenReturn(List.of(1L, 2L));
        when(accounts.lock(any())).thenAnswer(call -> {
            User user = new User();
            user.setDeletionRequestedAt(LocalDateTime.now().minusDays(31));
            return user;
        });
        doThrow(new IllegalStateException("table is busy")).when(second).forget(1L);

        new PrivacyService(accounts, List.of(first, second), mock(TripSafety.class), transactions).nightlyCleanup();

        verify(first).forget(1L);
        verify(second).forget(2L);
        verify(transactions, times(1)).rollback(any()); // 1 numaradan hiçbir şey silinmedi, yarın yeniden denenir
        verify(transactions, times(1)).commit(any());
    }
}
