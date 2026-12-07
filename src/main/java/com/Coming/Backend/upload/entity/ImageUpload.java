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
 * R2 이미지 업로드 기록. 상태 전이는 동시 실행(정리 배치·블루-그린 두 슬롯)에 안전하도록
 * 리포지토리의 조건부 UPDATE로 처리한다.
 */
@Entity
@Table(name = "image_upload")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
public class ImageUpload extends BaseCreatedEntity {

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

    public static ImageUpload pending(Long userId, UploadPurpose purpose, String objectKey, String contentType) {
        return ImageUpload.builder()
                .userId(userId)
                .purpose(purpose)
                .objectKey(objectKey)
                .contentType(contentType)
                .status(ImageUploadStatus.PENDING)
                .build();
    }

    public boolean isOwnedBy(Long userId) {
        return this.userId.equals(userId);
    }

    /** 파일 확인을 마쳤는지 (COMPLETED·ATTACHED). 완료 API를 다시 호출하면 같은 응답을 돌려준다. */
    public boolean isVerified() {
        return status == ImageUploadStatus.COMPLETED || status == ImageUploadStatus.ATTACHED;
    }
}
