package com.Coming.Backend.upload.repository;

import com.Coming.Backend.upload.entity.ImageUpload;
import com.Coming.Backend.upload.entity.ImageUploadStatus;
import com.Coming.Backend.upload.entity.ImageUploadTargetType;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

/**
 * 상태 전이는 모두 "현재 상태 조건"을 건 UPDATE로 처리해 정리 배치·블루-그린 두 슬롯이 동시에 돌아도
 * 다른 쪽의 변경을 덮어쓰지 않는다. 변경 메서드는 호출한 쪽에 트랜잭션이 없으면(정리 배치·커밋 후 리스너)
 * 메서드마다 따로 커밋한다.
 */
public interface ImageUploadRepository extends JpaRepository<ImageUpload, Long> {

    long countByUserIdAndCreatedAtAfter(Long userId, LocalDateTime since);

    Optional<ImageUpload> findByObjectKey(String objectKey);

    List<ImageUpload> findByTargetTypeAndTargetIdAndStatus(
            ImageUploadTargetType targetType, Long targetId, ImageUploadStatus status);

    List<ImageUpload> findByIdInAndStatus(Collection<Long> ids, ImageUploadStatus status);

    List<ImageUpload> findByStatusOrderByIdAsc(ImageUploadStatus status, Limit limit);

    /**
     * PENDING 업로드를 COMPLETED로 바꾼다.
     *
     * @return 바뀐 행 수. 이미 완료됐거나 삭제 대상이 됐으면 0
     */
    @Transactional
    @Modifying
    @Query("UPDATE ImageUpload u SET u.status = com.Coming.Backend.upload.entity.ImageUploadStatus.COMPLETED, "
            + "u.sizeBytes = :sizeBytes, u.completedAt = :now "
            + "WHERE u.id = :id AND u.status = com.Coming.Backend.upload.entity.ImageUploadStatus.PENDING")
    int markCompleted(@Param("id") Long id, @Param("sizeBytes") long sizeBytes, @Param("now") LocalDateTime now);

    /**
     * COMPLETED 업로드를 대상에 연결(ATTACHED)한다. 같은 업로드를 동시에 두 곳에 연결하면 하나만 1을 받는다.
     *
     * @return 바뀐 행 수. COMPLETED가 아니면(이미 연결됐거나 정리 대상이 됐으면) 0
     */
    @Transactional
    @Modifying
    @Query("UPDATE ImageUpload u SET u.status = com.Coming.Backend.upload.entity.ImageUploadStatus.ATTACHED, "
            + "u.attachedAt = :now, u.targetType = :targetType, u.targetId = :targetId "
            + "WHERE u.id = :id AND u.status = com.Coming.Backend.upload.entity.ImageUploadStatus.COMPLETED")
    int markAttached(@Param("id") Long id, @Param("targetType") ImageUploadTargetType targetType,
            @Param("targetId") Long targetId, @Param("now") LocalDateTime now);

    /**
     * ATTACHED 업로드를 DELETING으로 바꾼다.
     *
     * @return 바뀐 행 수
     */
    @Transactional
    @Modifying
    @Query("UPDATE ImageUpload u SET u.status = com.Coming.Backend.upload.entity.ImageUploadStatus.DELETING "
            + "WHERE u.id IN :ids AND u.status = com.Coming.Backend.upload.entity.ImageUploadStatus.ATTACHED")
    int markDeletingAttached(@Param("ids") Collection<Long> ids);

    /**
     * 생성 후 cutoff가 지난 PENDING·COMPLETED 업로드를 최대 limit건 DELETING으로 바꾼다.
     * 바깥 WHERE에도 상태 조건을 둔다. 하위 쿼리가 고른 뒤 다른 트랜잭션이 그 행을 ATTACHED로 바꾸고 커밋하면,
     * PostgreSQL은 잠금을 기다린 UPDATE의 바깥 조건만 새 행 버전으로 다시 확인하므로 연결된 사진이 DELETING으로 덮이지 않는다.
     *
     * @return 바뀐 행 수
     */
    @Transactional
    @Modifying
    @Query(value = "UPDATE image_upload SET status = 'DELETING' WHERE status IN ('PENDING', 'COMPLETED') AND id IN ("
            + "SELECT id FROM image_upload WHERE status IN ('PENDING', 'COMPLETED') AND created_at <= :cutoff "
            + "ORDER BY id LIMIT :limit)", nativeQuery = true)
    int markExpiredAsDeleting(@Param("cutoff") LocalDateTime cutoff, @Param("limit") int limit);

    /**
     * 기록을 지운다. 이미 지워졌으면 0을 돌려주고 예외를 내지 않는다.
     */
    @Transactional
    @Modifying
    @Query("DELETE FROM ImageUpload u WHERE u.id = :id")
    int deleteRecord(@Param("id") Long id);
}
