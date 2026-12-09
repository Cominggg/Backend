package com.Coming.Backend.notice.repository;

import com.Coming.Backend.notice.entity.Notice;
import org.springframework.data.domain.Pageable;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface NoticeRepository extends JpaRepository<Notice, Long> {

    @Query("SELECT n FROM Notice n WHERE n.active = true ORDER BY n.createdAt DESC, n.id DESC")
    List<Notice> findActiveNotices(Pageable pageable);

    /**
     * 본문 사진의 연결 계획(plan)과 반영(apply) 사이에 같은 공지의 다른 수정·삭제가 끼지 않도록 행을 잠근다.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT n FROM Notice n WHERE n.id = :id")
    Optional<Notice> findByIdForUpdate(@Param("id") Long id);
}
