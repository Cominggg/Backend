package com.Coming.Backend.auth.scheduler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import com.Coming.Backend.auth.service.WithdrawnIdentityService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.scheduling.annotation.Scheduled;

@ExtendWith(MockitoExtension.class)
class WithdrawnIdentityCleanupSchedulerTest {

    @InjectMocks
    private WithdrawnIdentityCleanupScheduler withdrawnIdentityCleanupScheduler;

    @Mock
    private WithdrawnIdentityService withdrawnIdentityService;

    @Test
    void should_call_delete_expired_without_exception_when_no_expired_identity_exists() {
        // given
        given(withdrawnIdentityService.deleteExpired()).willReturn(0);

        // when & then
        assertThatCode(() -> withdrawnIdentityCleanupScheduler.deleteExpired()).doesNotThrowAnyException();
        verify(withdrawnIdentityService).deleteExpired();
    }

    @Test
    void should_call_delete_expired_without_exception_when_expired_identities_are_deleted() {
        // given
        given(withdrawnIdentityService.deleteExpired()).willReturn(3);

        // when & then
        assertThatCode(() -> withdrawnIdentityCleanupScheduler.deleteExpired()).doesNotThrowAnyException();
        verify(withdrawnIdentityService).deleteExpired();
    }

    @Test
    void should_be_scheduled_daily_at_4am_kst_when_annotation_inspected() throws Exception {
        // given
        Scheduled scheduled = WithdrawnIdentityCleanupScheduler.class
                .getMethod("deleteExpired")
                .getAnnotation(Scheduled.class);

        // when & then
        assertThat(scheduled).isNotNull();
        assertThat(scheduled.cron()).isEqualTo("0 0 4 * * *");
        assertThat(scheduled.zone()).isEqualTo("Asia/Seoul");
    }
}
