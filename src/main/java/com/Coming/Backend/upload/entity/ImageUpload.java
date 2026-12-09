package com.Coming.Backend.upload.entity;

import com.Coming.Backend.common.entity.BaseCreatedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * R2 이미지 업로드 기록. {@code object_key}는 공개되는 최종 키이고, presigned PUT을 받는 스테이징 키
 * ({@code incoming/{UUID}})는 최종 키와 같은 UUID로 계산한다. 상태 전이는 동시 실행(정리 배치·블루-그린 두 슬롯)에 안전하도록
 * 리포지토리의 조건부 UPDATE로 처리한다.
 */
@Entity
@Table(name = "image_upload")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
public class ImageUpload extends BaseCreatedEntity {

    public static final String STAGING_KEY_PREFIX = "incoming/";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "purpose", nullable = false, length = 20)
    private UploadPurpose purpose;

    @Column(name = "object_key", nullable = false, length = 255, unique = true)
    private String objectKey;

    @Column(name = "content_type", nullable = false, length = 20)
    private String contentType;

    /** complete 시 확인한 크기 (메타데이터 제거 후). */
    @Column(name = "size_bytes")
    private Long sizeBytes;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ImageUploadStatus status;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    @Column(name = "attached_at")
    private LocalDateTime attachedAt;

    /** ATTACHED일 때 연결된 대상. */
    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", length = 20)
    private ImageUploadTargetType targetType;

    @Column(name = "target_id")
    private Long targetId;

    public static ImageUpload pending(Long userId, UploadPurpose purpose, String objectKey, String contentType) {
        return ImageUpload.builder()
                .userId(userId)
                .purpose(purpose)
                .objectKey(objectKey)
                .contentType(contentType)
                .status(ImageUploadStatus.PENDING)
                .build();
    }

    /** presigned PUT을 받는 스테이징 키. 최종 키 파일명의 UUID를 쓴다. */
    public String getStagingKey() {
        String fileName = objectKey.substring(objectKey.lastIndexOf('/') + 1);
        return STAGING_KEY_PREFIX + fileName.substring(0, fileName.lastIndexOf('.'));
    }

    public boolean isOwnedBy(Long userId) {
        return this.userId.equals(userId);
    }

    /** 파일 확인을 마쳤는지 (COMPLETED·ATTACHED). 완료 API를 다시 호출하면 같은 응답을 돌려준다. */
    public boolean isVerified() {
        return status == ImageUploadStatus.COMPLETED || status == ImageUploadStatus.ATTACHED;
    }
}
