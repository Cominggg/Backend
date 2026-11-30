package com.Coming.Backend.auth.repository;

import com.Coming.Backend.auth.entity.WithdrawnIdentity;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WithdrawnIdentityRepository extends JpaRepository<WithdrawnIdentity, Long> {

    /**
     * 보관 기간이 남은 정지 중 탈퇴 기록 중 만료가 가장 늦은 것. 재가입 가능 시점 안내에 쓴다.
     */
    Optional<WithdrawnIdentity> findFirstByIdentityHashAndSuspendedWithdrawalTrueAndExpiresAtAfterOrderByExpiresAtDesc(
            String identityHash, LocalDateTime now);

    /**
     * 보관 기간이 지난 기록을 지운다.
     *
     * @return 삭제한 행 수
     */
    @Modifying
    @Query("DELETE FROM WithdrawnIdentity w WHERE w.expiresAt <= :now")
    int deleteExpired(@Param("now") LocalDateTime now);
}
