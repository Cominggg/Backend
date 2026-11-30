package com.Coming.Backend.auth.repository;

import com.Coming.Backend.auth.entity.User;
import com.Coming.Backend.auth.entity.UserStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByProviderAndProviderId(String provider, String providerId);

    /**
     * 회원 행에 쓰기 락을 걸고 조회한다. 정지·정지 해제·탈퇴가 같은 회원을 동시에 처리할 때
     * 나중 트랜잭션이 앞선 변경을 덮어쓰지 않도록 한 번에 하나씩 처리한다.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM User u WHERE u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") Long id);

    List<User> findAllByIdIn(Collection<Long> ids);

    boolean existsByNickname(String nickname);

    List<User> findByStatusIn(Collection<UserStatus> statuses);

    Page<User> findByStatusIn(Collection<UserStatus> statuses, Pageable pageable);

    /**
     * 이메일 또는 닉네임에 keyword가 포함된 회원을 대소문자 구분 없이 조회한다. keyword의 %·_는 \로 이스케이프해 넘긴다.
     */
    @Query("""
            SELECT u FROM User u
            WHERE u.status IN :statuses
              AND (LOWER(u.email) LIKE LOWER(CONCAT('%', :keyword, '%')) ESCAPE '\\'
                   OR LOWER(u.nickname) LIKE LOWER(CONCAT('%', :keyword, '%')) ESCAPE '\\')
            """)
    Page<User> searchByEmailOrNickname(@Param("keyword") String keyword,
                                       @Param("statuses") Collection<UserStatus> statuses,
                                       Pageable pageable);
}
