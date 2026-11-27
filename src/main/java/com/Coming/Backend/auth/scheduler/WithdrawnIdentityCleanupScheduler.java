package com.Coming.Backend.auth.scheduler;

import com.Coming.Backend.auth.service.WithdrawnIdentityService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 보관 기간이 지난 탈퇴 회원 식별자 해시를 매일 삭제한다 (개인정보처리방침 v1.2 제3조, 지체 없는 파기).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class WithdrawnIdentityCleanupScheduler {

    private final WithdrawnIdentityService withdrawnIdentityService;

    @Scheduled(cron = "0 0 4 * * *", zone = "Asia/Seoul")
    public void deleteExpired() {
        int deletedCount = withdrawnIdentityService.deleteExpired();
        if (deletedCount > 0) {
            log.info("만료된 탈퇴 식별자 해시 삭제 — 건수: {}", deletedCount);
        }
    }
}
