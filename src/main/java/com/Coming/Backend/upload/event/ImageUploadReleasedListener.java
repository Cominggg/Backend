package com.Coming.Backend.upload.event;

import com.Coming.Backend.upload.entity.ImageUploadStatus;
import com.Coming.Backend.upload.repository.ImageUploadRepository;
import com.Coming.Backend.upload.service.ImageUploadCleanupService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 도메인 트랜잭션이 커밋된 직후 빠진 사진의 객체와 기록을 지운다. 실패분은 DELETING으로 남아 정리 배치가 다시 시도한다.
 * 끝난 트랜잭션에 참여하지 않도록 트랜잭션 밖(NOT_SUPPORTED)에서 실행해 리포지토리 변경이 건마다 커밋되게 한다.
 */
@Component
@RequiredArgsConstructor
public class ImageUploadReleasedListener {

    private final ImageUploadRepository imageUploadRepository;
    private final ImageUploadCleanupService imageUploadCleanupService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void onReleased(ImageUploadReleasedEvent event) {
        imageUploadCleanupService.purge(
                imageUploadRepository.findByIdInAndStatus(event.uploadIds(), ImageUploadStatus.DELETING));
    }
}
