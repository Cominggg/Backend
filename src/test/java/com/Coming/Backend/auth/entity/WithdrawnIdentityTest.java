package com.Coming.Backend.auth.entity;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class WithdrawnIdentityTest {

    private static final String IDENTITY_HASH = "a".repeat(64);
    private static final LocalDateTime WITHDRAWN_AT = LocalDateTime.of(2026, 12, 1, 10, 0);

    @Test
    void should_expire_after_30_days_and_not_be_suspended_withdrawal_when_general() {
        // given & when
        WithdrawnIdentity identity = WithdrawnIdentity.general(IDENTITY_HASH, WITHDRAWN_AT);

        // then
        assertThat(identity.getIdentityHash()).isEqualTo(IDENTITY_HASH);
        assertThat(identity.isSuspendedWithdrawal()).isFalse();
        assertThat(identity.getExpiresAt()).isEqualTo(WITHDRAWN_AT.plusDays(30));
    }

    @Test
    void should_expire_at_suspended_until_when_suspension_ends_after_30_days() {
        // given
        LocalDateTime suspendedUntil = WITHDRAWN_AT.plusDays(90);

        // when
        WithdrawnIdentity identity = WithdrawnIdentity.suspended(IDENTITY_HASH, suspendedUntil, WITHDRAWN_AT);

        // then
        assertThat(identity.isSuspendedWithdrawal()).isTrue();
        assertThat(identity.getExpiresAt()).isEqualTo(suspendedUntil);
    }

    @Test
    void should_expire_after_30_days_when_suspension_ends_before_30_days() {
        // given
        LocalDateTime suspendedUntil = WITHDRAWN_AT.plusDays(7);

        // when
        WithdrawnIdentity identity = WithdrawnIdentity.suspended(IDENTITY_HASH, suspendedUntil, WITHDRAWN_AT);

        // then
        assertThat(identity.isSuspendedWithdrawal()).isTrue();
        assertThat(identity.getExpiresAt()).isEqualTo(WITHDRAWN_AT.plusDays(30));
    }

    @Test
    void should_expire_after_1_year_when_permanently_suspended() {
        // given & when
        WithdrawnIdentity identity = WithdrawnIdentity.suspended(IDENTITY_HASH, null, WITHDRAWN_AT);

        // then
        assertThat(identity.isSuspendedWithdrawal()).isTrue();
        assertThat(identity.getExpiresAt()).isEqualTo(WITHDRAWN_AT.plusYears(1));
    }
}
