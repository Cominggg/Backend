package com.Coming.Backend.upload.event;

import com.Coming.Backend.upload.entity.ImageUploadStatus;
import com.Coming.Backend.upload.repository.ImageUploadRepository;
import com.Coming.Backend.upload.service.ImageUploadCleanupService;
import com.Coming.Backend.upload.storage.ImageStorage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 도메인 트랜잭션이 커밋된 직후 빠진 사진의 객체와 기록을 지운다. 실패해도 로그만 남기고, 실패분은 DELETING으로 남아
 * 정리 배치가 다시 시도한다.
 * 끝난 트랜잭션에 참여하지 않도록 트랜잭션 밖(NOT_SUPPORTED)에서 실행해 리포지토리 변경이 건마다 커밋되게 한다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ImageUploadReleasedListener {

    private final ImageUploadRepository imageUploadRepository;
    private final ImageUploadCleanupService imageUploadCleanupService;
    private final ImageStorage imageStorage;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void onReleased(ImageUploadReleasedEvent event) {
        try {
            imageUploadCleanupService.purge(
                    imageUploadRepository.findByIdInAndStatus(event.uploadIds(), ImageUploadStatus.DELETING));
        } catch (RuntimeException e) {
            // 도메인 변경은 이미 커밋됐으므로 요청을 실패시키지 않는다. DELETING으로 남은 건은 정리 배치가 지운다.
            log.warn("커밋 후 이미지 삭제 실패 — uploadIds: {}, error: {}", event.uploadIds(), e.getMessage());
        }
    }

    /**
     * 업로드 기록이 없는 객체(Data가 옮긴 공연 포스터)는 정리 배치가 모르므로 실패하면 객체가 남는다.
     * 다시 시도할 곳이 없어 ERROR로 객체 키를 남기고 수동으로 지운다(권리자 삭제 요청 대응이 걸려 있다).
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void onUnrecordedReleased(UnrecordedImageReleasedEvent event) {
        try {
            imageStorage.delete(event.objectKey());
        } catch (RuntimeException e) {
            log.error("커밋 후 기록 없는 이미지 삭제 실패, 수동 삭제 필요 — objectKey: {}", event.objectKey(), e);
        }
    }
}
