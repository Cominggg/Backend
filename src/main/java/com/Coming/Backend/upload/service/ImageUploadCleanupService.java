package com.Coming.Backend.upload.service;

import com.Coming.Backend.upload.entity.ImageUpload;
import com.Coming.Backend.upload.entity.ImageUploadStatus;
import com.Coming.Backend.upload.repository.ImageUploadRepository;
import com.Coming.Backend.upload.storage.ImageStorage;
import java.time.Duration;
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
     * ① 생성 후 24시간이 지난 PENDING·COMPLETED를 DELETING으로 바꾸고 ② DELETING의 객체와 기록을 지운다.
     * 각 단계 최대 500건이며 남은 건은 다음 회차에 처리한다.
     */
    public CleanupResult cleanUp() {
        int marked = imageUploadRepository.markExpiredAsDeleting(
                LocalDateTime.now().minus(UNATTACHED_RETENTION), BATCH_SIZE);
        int purged = purge(imageUploadRepository.findByStatusOrderByIdAsc(
                ImageUploadStatus.DELETING, Limit.of(BATCH_SIZE)));
        return new CleanupResult(marked, purged);
    }

    /**
     * 객체를 지운 뒤 기록을 지운다. 객체 삭제에 실패한 건은 DELETING으로 남겨 다음 정리 배치가 다시 시도한다.
     *
     * @return 기록까지 지운 건수
     */
    public int purge(List<ImageUpload> uploads) {
        int purged = 0;
        for (ImageUpload upload : uploads) {
            try {
                imageStorage.delete(upload.getObjectKey());
                imageUploadRepository.deleteRecord(upload.getId());
                purged++;
            } catch (RuntimeException e) {
                log.warn("이미지 업로드 삭제 실패 — uploadId: {}, error: {}", upload.getId(), e.getMessage());
            }
        }
        return purged;
    }

    public record CleanupResult(int marked, int purged) {
    }
}
