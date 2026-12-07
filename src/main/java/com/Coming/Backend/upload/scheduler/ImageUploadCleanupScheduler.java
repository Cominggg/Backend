package com.Coming.Backend.upload.scheduler;

import com.Coming.Backend.upload.service.ImageUploadCleanupService;
import com.Coming.Backend.upload.service.ImageUploadCleanupService.CleanupResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 매시 정각에 연결되지 않은 업로드와 삭제 대상 업로드를 정리한다 (image-policy.md "수명 주기").
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ImageUploadCleanupScheduler {

    private final ImageUploadCleanupService imageUploadCleanupService;

    @Scheduled(cron = "0 0 * * * *", zone = "Asia/Seoul")
    public void cleanUp() {
        CleanupResult result = imageUploadCleanupService.cleanUp();
        if (result.marked() > 0 || result.purged() > 0 || result.stagingDeleted() > 0) {
            log.info("이미지 업로드 정리 — 삭제 대상 전환: {}, 삭제: {}, 스테이징 삭제: {}",
                    result.marked(), result.purged(), result.stagingDeleted());
        }
    }
}
