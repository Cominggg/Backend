package com.Coming.Backend.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import com.Coming.Backend.auth.entity.User;
import com.Coming.Backend.auth.entity.UserRole;
import com.Coming.Backend.auth.entity.UserStatus;
import com.Coming.Backend.auth.entity.WithdrawnIdentity;
import com.Coming.Backend.auth.exception.RejoinRestrictedException;
import com.Coming.Backend.auth.repository.WithdrawnIdentityRepository;
import com.Coming.Backend.common.exception.ErrorCode;
import com.Coming.Backend.report.entity.ReportReason;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class WithdrawnIdentityServiceTest {

    @InjectMocks
    private WithdrawnIdentityService withdrawnIdentityService;

    @Mock
    private WithdrawnIdentityRepository withdrawnIdentityRepository;

    @Mock
    private WithdrawnIdentityHasher withdrawnIdentityHasher;

    private static final String PROVIDER = "google";
    private static final String PROVIDER_ID = "provider-123";
    private static final String IDENTITY_HASH = "a".repeat(64);
    private static final LocalDateTime WITHDRAWN_AT = LocalDateTime.of(2026, 12, 3, 10, 0);

    private User buildActiveUser() {
        return User.builder()
                .provider(PROVIDER)
                .providerId(PROVIDER_ID)
                .status(UserStatus.ACTIVE)
                .role(UserRole.USER)
                .build();
    }

    private WithdrawnIdentity captureSaved() {
        ArgumentCaptor<WithdrawnIdentity> captor = ArgumentCaptor.forClass(WithdrawnIdentity.class);
        verify(withdrawnIdentityRepository).save(captor.capture());
        return captor.getValue();
    }

    @Test
    void should_save_general_withdrawal_when_active_user_given() {
        // given
        User user = buildActiveUser();
        given(withdrawnIdentityHasher.hash(PROVIDER, PROVIDER_ID)).willReturn(IDENTITY_HASH);

        // when
        withdrawnIdentityService.retain(user, WITHDRAWN_AT);

        // then
        verify(withdrawnIdentityHasher).hash(PROVIDER, PROVIDER_ID);
        WithdrawnIdentity saved = captureSaved();
        assertThat(saved.getIdentityHash()).isEqualTo(IDENTITY_HASH);
        assertThat(saved.isSuspendedWithdrawal()).isFalse();
        assertThat(saved.getExpiresAt()).isEqualTo(WITHDRAWN_AT.plusDays(30));
    }

    @Test
    void should_save_suspended_withdrawal_when_user_under_suspension_given() {
        // given
        User user = buildActiveUser();
        LocalDateTime suspendedUntil = LocalDateTime.now().plusYears(2);
        user.suspend(suspendedUntil, ReportReason.SPAM, null);
        given(withdrawnIdentityHasher.hash(PROVIDER, PROVIDER_ID)).willReturn(IDENTITY_HASH);

        // when
        withdrawnIdentityService.retain(user, WITHDRAWN_AT);

        // then
        WithdrawnIdentity saved = captureSaved();
        assertThat(saved.getIdentityHash()).isEqualTo(IDENTITY_HASH);
        assertThat(saved.isSuspendedWithdrawal()).isTrue();
        assertThat(saved.getExpiresAt()).isEqualTo(suspendedUntil);
    }

    @Test
    void should_save_suspended_withdrawal_for_1_year_when_permanently_suspended_user_given() {
        // given
        User user = buildActiveUser();
        user.suspend(null, ReportReason.SPAM, null);
        given(withdrawnIdentityHasher.hash(PROVIDER, PROVIDER_ID)).willReturn(IDENTITY_HASH);

        // when
        withdrawnIdentityService.retain(user, WITHDRAWN_AT);

        // then
        WithdrawnIdentity saved = captureSaved();
        assertThat(saved.isSuspendedWithdrawal()).isTrue();
        assertThat(saved.getExpiresAt()).isEqualTo(WITHDRAWN_AT.plusYears(1));
    }

    @Test
    void should_save_general_withdrawal_when_suspension_already_expired() {
        // given
        User user = buildActiveUser();
        user.suspend(LocalDateTime.now().minusDays(1), ReportReason.SPAM, null);
        given(withdrawnIdentityHasher.hash(PROVIDER, PROVIDER_ID)).willReturn(IDENTITY_HASH);

        // when
        withdrawnIdentityService.retain(user, WITHDRAWN_AT);

        // then
        WithdrawnIdentity saved = captureSaved();
        assertThat(saved.isSuspendedWithdrawal()).isFalse();
        assertThat(saved.getExpiresAt()).isEqualTo(WITHDRAWN_AT.plusDays(30));
    }

    @Test
    void should_throw_rejoin_restricted_exception_when_suspended_withdrawal_record_exists() {
        // given
        LocalDateTime suspendedUntil = LocalDateTime.now().plusDays(60);
        WithdrawnIdentity record = WithdrawnIdentity.suspended(IDENTITY_HASH, suspendedUntil, WITHDRAWN_AT);
        given(withdrawnIdentityHasher.hash(PROVIDER, PROVIDER_ID)).willReturn(IDENTITY_HASH);
        given(withdrawnIdentityRepository
                .findFirstByIdentityHashAndSuspendedWithdrawalTrueAndExpiresAtAfterOrderByExpiresAtDesc(
                        eq(IDENTITY_HASH), any(LocalDateTime.class)))
                .willReturn(Optional.of(record));

        // when & then
        assertThatThrownBy(() -> withdrawnIdentityService.validateRejoinAllowed(PROVIDER, PROVIDER_ID))
                .isInstanceOf(RejoinRestrictedException.class)
                .hasMessage(ErrorCode.REJOIN_RESTRICTED.getMessage())
                .extracting(e -> ((RejoinRestrictedException) e).getRejoinAvailableAt())
                .isEqualTo(record.getExpiresAt());
    }

    @Test
    void should_not_throw_when_no_suspended_withdrawal_record_exists() {
        // given
        given(withdrawnIdentityHasher.hash(PROVIDER, PROVIDER_ID)).willReturn(IDENTITY_HASH);
        given(withdrawnIdentityRepository
                .findFirstByIdentityHashAndSuspendedWithdrawalTrueAndExpiresAtAfterOrderByExpiresAtDesc(
                        eq(IDENTITY_HASH), any(LocalDateTime.class)))
                .willReturn(Optional.empty());

        // when & then
        assertThatCode(() -> withdrawnIdentityService.validateRejoinAllowed(PROVIDER, PROVIDER_ID))
                .doesNotThrowAnyException();
    }

    @Test
    void should_return_deleted_count_when_delete_expired() {
        // given
        given(withdrawnIdentityRepository.deleteExpired(any(LocalDateTime.class))).willReturn(3);

        // when
        int deleted = withdrawnIdentityService.deleteExpired();

        // then
        assertThat(deleted).isEqualTo(3);
    }
}
