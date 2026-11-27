package com.Coming.Backend.auth.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.Coming.Backend.auth.entity.WithdrawnIdentity;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class WithdrawnIdentityRepositoryTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 1, 12, 0, 0);
    private static final String HASH = "withdrawn-identity-repo-test-hash-a";
    private static final String OTHER_HASH = "withdrawn-identity-repo-test-hash-b";

    @Autowired
    private WithdrawnIdentityRepository withdrawnIdentityRepository;

    private WithdrawnIdentity save(String hash, boolean suspendedWithdrawal, LocalDateTime expiresAt) {
        return withdrawnIdentityRepository.save(WithdrawnIdentity.builder()
                .identityHash(hash)
                .suspendedWithdrawal(suspendedWithdrawal)
                .expiresAt(expiresAt)
                .build());
    }

    private Optional<WithdrawnIdentity> findActiveSuspended(String hash) {
        return withdrawnIdentityRepository
                .findFirstByIdentityHashAndSuspendedWithdrawalTrueAndExpiresAtAfterOrderByExpiresAtDesc(hash, NOW);
    }

    @Test
    void should_return_latest_expiring_record_when_multiple_suspended_withdrawals_given() {
        // given
        save(HASH, true, NOW.plusDays(30));
        WithdrawnIdentity latest = save(HASH, true, NOW.plusDays(90));
        save(HASH, true, NOW.plusDays(60));

        // when
        Optional<WithdrawnIdentity> result = findActiveSuspended(HASH);

        // then
        assertThat(result).get().extracting(WithdrawnIdentity::getId).isEqualTo(latest.getId());
    }

    @Test
    void should_return_empty_when_only_normal_withdrawal_given() {
        // given
        save(HASH, false, NOW.plusDays(30));

        // when
        Optional<WithdrawnIdentity> result = findActiveSuspended(HASH);

        // then
        assertThat(result).isEmpty();
    }

    @Test
    void should_return_empty_when_suspended_withdrawal_expired() {
        // given
        save(HASH, true, NOW);
        save(HASH, true, NOW.minusDays(1));

        // when
        Optional<WithdrawnIdentity> result = findActiveSuspended(HASH);

        // then
        assertThat(result).isEmpty();
    }

    @Test
    void should_return_empty_when_other_hash_given() {
        // given
        save(OTHER_HASH, true, NOW.plusDays(30));

        // when
        Optional<WithdrawnIdentity> result = findActiveSuspended(HASH);

        // then
        assertThat(result).isEmpty();
    }

    @Test
    void should_delete_only_expired_records_when_delete_expired() {
        // given
        WithdrawnIdentity expiredAtNow = save(HASH, true, NOW);
        WithdrawnIdentity expiredBefore = save(HASH, false, NOW.minusDays(1));
        WithdrawnIdentity notExpired = save(HASH, true, NOW.plusSeconds(1));
        long expectedDeleted = withdrawnIdentityRepository.findAll().stream()
                .filter(w -> !w.getExpiresAt().isAfter(NOW))
                .count();

        // when
        int deleted = withdrawnIdentityRepository.deleteExpired(NOW);

        // then
        assertThat(deleted).isEqualTo(expectedDeleted);
        assertThat(withdrawnIdentityRepository.existsById(expiredAtNow.getId())).isFalse();
        assertThat(withdrawnIdentityRepository.existsById(expiredBefore.getId())).isFalse();
        assertThat(withdrawnIdentityRepository.existsById(notExpired.getId())).isTrue();
    }
}
