package com.Coming.Backend.auth.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.time.Period;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 탈퇴 회원의 소셜 로그인 식별자 HMAC 해시. 회원과 연결하지 않으며 재가입 제한 확인에만 쓴다.
 * 같은 소셜 계정이 보관 기간 안에 다시 탈퇴하면 행이 하나 더 쌓인다.
 */
@Entity
@Table(name = "withdrawn_identity")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
public class WithdrawnIdentity {

    private static final Period GENERAL_RETENTION = Period.ofDays(30);
    private static final Period PERMANENT_SUSPENSION_RETENTION = Period.ofYears(1);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "identity_hash", nullable = false, length = 64)
    private String identityHash;

    @Column(name = "suspended_withdrawal", nullable = false)
    private boolean suspendedWithdrawal;

    @Column(name = "expires_at", nullable = false)
    private LocalDateTime expiresAt;

    /**
     * 일반 탈퇴: 탈퇴일로부터 30일 보관한다.
     */
    public static WithdrawnIdentity general(String identityHash, LocalDateTime withdrawnAt) {
        return new WithdrawnIdentity(null, identityHash, false, withdrawnAt.plus(GENERAL_RETENTION));
    }

    /**
     * 정지 중 탈퇴: 탈퇴일로부터 30일과 정지 종료일 중 늦은 날까지, 영구 정지면 탈퇴일로부터 1년 보관한다.
     *
     * @param suspendedUntil null이면 영구 정지
     */
    public static WithdrawnIdentity suspended(String identityHash, LocalDateTime suspendedUntil,
            LocalDateTime withdrawnAt) {
        LocalDateTime generalExpiry = withdrawnAt.plus(GENERAL_RETENTION);
        LocalDateTime expiresAt = suspendedUntil == null
                ? withdrawnAt.plus(PERMANENT_SUSPENSION_RETENTION)
                : max(generalExpiry, suspendedUntil);
        return new WithdrawnIdentity(null, identityHash, true, expiresAt);
    }

    private static LocalDateTime max(LocalDateTime a, LocalDateTime b) {
        return a.isAfter(b) ? a : b;
    }
}
