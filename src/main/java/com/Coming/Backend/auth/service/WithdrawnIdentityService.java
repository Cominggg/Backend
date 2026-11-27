package com.Coming.Backend.auth.service;

import com.Coming.Backend.auth.entity.User;
import com.Coming.Backend.auth.entity.UserStatus;
import com.Coming.Backend.auth.entity.WithdrawnIdentity;
import com.Coming.Backend.auth.exception.RejoinRestrictedException;
import com.Coming.Backend.auth.repository.WithdrawnIdentityRepository;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 탈퇴 회원의 소셜 로그인 식별자 해시를 보관하고, 정지 중 탈퇴한 회원의 재가입을 막는다.
 * 보관 기간은 개인정보처리방침 v1.2 제3조를 따른다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WithdrawnIdentityService {

    private final WithdrawnIdentityRepository withdrawnIdentityRepository;
    private final WithdrawnIdentityHasher withdrawnIdentityHasher;

    /**
     * 탈퇴하는 회원의 식별자 해시를 보관한다. 정지 정보와 provider_id가 지워지기 전(User.withdraw() 전)에 호출해야 한다.
     * 정지 기간이 이미 지난 회원은 일반 탈퇴로 본다.
     */
    @Transactional
    public void retain(User user, LocalDateTime withdrawnAt) {
        String identityHash = withdrawnIdentityHasher.hash(user.getProvider(), user.getProviderId());
        WithdrawnIdentity identity = isUnderSuspension(user)
                ? WithdrawnIdentity.suspended(identityHash, user.getSuspendedUntil(), withdrawnAt)
                : WithdrawnIdentity.general(identityHash, withdrawnAt);
        withdrawnIdentityRepository.save(identity);
    }

    /**
     * 정지 중 탈퇴 기록이 보관 기간 안에 있으면 가입을 거부한다.
     *
     * @throws RejoinRestrictedException 보관 중인 정지 중 탈퇴 기록이 있는 경우
     */
    @Transactional(readOnly = true)
    public void validateRejoinAllowed(String provider, String providerId) {
        String identityHash = withdrawnIdentityHasher.hash(provider, providerId);
        withdrawnIdentityRepository
                .findFirstByIdentityHashAndSuspendedWithdrawalTrueAndExpiresAtAfterOrderByExpiresAtDesc(
                        identityHash, LocalDateTime.now())
                .ifPresent(identity -> {
                    log.warn("정지 중 탈퇴 회원의 재가입 시도 — provider: {}", provider);
                    throw new RejoinRestrictedException(identity.getExpiresAt());
                });
    }

    /**
     * 보관 기간이 지난 식별자 해시를 삭제한다.
     *
     * @return 삭제한 행 수
     */
    @Transactional
    public int deleteExpired() {
        return withdrawnIdentityRepository.deleteExpired(LocalDateTime.now());
    }

    private boolean isUnderSuspension(User user) {
        return user.getStatus() == UserStatus.SUSPENDED && !user.isSuspensionExpired();
    }
}
