package com.Coming.Backend.upload.service;

import com.Coming.Backend.upload.entity.ImageUpload;
import com.Coming.Backend.upload.entity.ImageUploadStatus;
import com.Coming.Backend.upload.repository.ImageUploadRepository;
import com.Coming.Backend.upload.storage.ImageStorage;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;

/**
 * 연결되지 않은 업로드와 삭제 대상(DELETING) 업로드를 정리한다 (image-policy.md "수명 주기").
 * R2 입출력 동안 DB 트랜잭션을 잡지 않도록 트랜잭션을 두지 않고, 리포지토리 변경 메서드가 건마다 커밋한다.
 * 블루-그린 전환 중 두 슬롯이 동시에 돌아도 상태 조건 UPDATE와 "없는 객체 삭제 = 성공" 규칙으로 안전하다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ImageUploadCleanupService {

    static final Duration UNATTACHED_RETENTION = Duration.ofHours(24);
    static final int BATCH_SIZE = 500;

    private final ImageUploadRepository imageUploadRepository;
    private final ImageStorage imageStorage;

    /**
     * ① 생성 후 24시간이 지난 PENDING·COMPLETED를 DELETING으로 바꾸고 ② DELETING의 객체와 기록을 지운 뒤
     * ③ 24시간이 지나도 남은 스테이징 객체(완료 뒤 같은 URL로 다시 올린 것, 스테이징 삭제 실패분)를 지운다.
     * 각 단계 최대 500건이며 남은 건은 다음 회차에 처리한다. presigned URL은 발급 후 10분만 유효하므로
     * 24시간이 지난 스테이징 객체는 더 이상 완료될 수 없다.
     */
    public CleanupResult cleanUp() {
        LocalDateTime cutoff = LocalDateTime.now().minus(UNATTACHED_RETENTION);
        int marked = imageUploadRepository.markExpiredAsDeleting(cutoff, BATCH_SIZE);
        int purged = purge(imageUploadRepository.findByStatusOrderByIdAsc(
                ImageUploadStatus.DELETING, Limit.of(BATCH_SIZE)));
        int stagingDeleted = imageStorage.deleteObjectsOlderThan(
                ImageUpload.STAGING_KEY_PREFIX, Instant.now().minus(UNATTACHED_RETENTION), BATCH_SIZE);
        return new CleanupResult(marked, purged, stagingDeleted);
    }

    /**
     * 최종 객체와 스테이징 객체를 지운 뒤 기록을 지운다. 객체 삭제에 실패한 건은 DELETING으로 남겨
     * 다음 정리 배치가 다시 시도한다. 다른 슬롯이 먼저 지운 기록은 세지 않는다.
     *
     * @return 이번 호출에서 기록을 지운 건수
     */
    public int purge(List<ImageUpload> uploads) {
        int purged = 0;
        for (ImageUpload upload : uploads) {
            try {
                imageStorage.delete(upload.getObjectKey());
                imageStorage.delete(upload.getStagingKey());
                purged += imageUploadRepository.deleteRecord(upload.getId());
            } catch (RuntimeException e) {
                log.warn("이미지 업로드 삭제 실패 — uploadId: {}, error: {}", upload.getId(), e.getMessage());
            }
        }
        return purged;
    }

    public record CleanupResult(int marked, int purged, int stagingDeleted) {
    }
}
