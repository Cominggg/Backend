package com.Coming.Backend.upload.scheduler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import com.Coming.Backend.upload.service.ImageUploadCleanupService;
import com.Coming.Backend.upload.service.ImageUploadCleanupService.CleanupResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.scheduling.annotation.Scheduled;

@ExtendWith(MockitoExtension.class)
class ImageUploadCleanupSchedulerTest {

    @InjectMocks
    private ImageUploadCleanupScheduler imageUploadCleanupScheduler;

    @Mock
    private ImageUploadCleanupService imageUploadCleanupService;

    @Test
    void should_call_clean_up_without_exception_when_nothing_to_clean() {
        // given
        given(imageUploadCleanupService.cleanUp()).willReturn(new CleanupResult(0, 0, 0));

        // when & then
        assertThatCode(() -> imageUploadCleanupScheduler.cleanUp()).doesNotThrowAnyException();
        verify(imageUploadCleanupService).cleanUp();
    }

    @Test
    void should_call_clean_up_without_exception_when_uploads_cleaned() {
        // given
        given(imageUploadCleanupService.cleanUp()).willReturn(new CleanupResult(3, 5, 2));

        // when & then
        assertThatCode(() -> imageUploadCleanupScheduler.cleanUp()).doesNotThrowAnyException();
        verify(imageUploadCleanupService).cleanUp();
    }

    @Test
    void should_be_scheduled_hourly_on_the_hour_kst_when_annotation_inspected() throws Exception {
        // given
        Scheduled scheduled = ImageUploadCleanupScheduler.class
                .getMethod("cleanUp")
                .getAnnotation(Scheduled.class);

        // when & then
        assertThat(scheduled).isNotNull();
        assertThat(scheduled.cron()).isEqualTo("0 0 * * * *");
        assertThat(scheduled.zone()).isEqualTo("Asia/Seoul");
    }
}
