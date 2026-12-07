package com.Coming.Backend.upload.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.Coming.Backend.upload.entity.ImageUpload;
import com.Coming.Backend.upload.entity.ImageUploadStatus;
import com.Coming.Backend.upload.entity.UploadPurpose;
import com.Coming.Backend.upload.repository.ImageUploadRepository;
import com.Coming.Backend.upload.service.ImageUploadCleanupService.CleanupResult;
import com.Coming.Backend.upload.storage.ImageStorage;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Limit;

@ExtendWith(MockitoExtension.class)
class ImageUploadCleanupServiceTest {

    @InjectMocks
    private ImageUploadCleanupService imageUploadCleanupService;

    @Mock
    private ImageUploadRepository imageUploadRepository;

    @Mock
    private ImageStorage imageStorage;

    @Test
    void should_mark_expired_uploads_older_than_24_hours_up_to_500_when_cleaning_up() {
        // given
        given(imageUploadRepository.markExpiredAsDeleting(any(), eq(500))).willReturn(3);
        given(imageUploadRepository.findByStatusOrderByIdAsc(ImageUploadStatus.DELETING, Limit.of(500)))
                .willReturn(List.of());
        LocalDateTime before = LocalDateTime.now().minusHours(24);

        // when
        CleanupResult result = imageUploadCleanupService.cleanUp();

        // then
        ArgumentCaptor<LocalDateTime> captor = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(imageUploadRepository).markExpiredAsDeleting(captor.capture(), eq(500));
        assertThat(captor.getValue()).isBetween(before, LocalDateTime.now().minusHours(24));
        assertThat(result).isEqualTo(new CleanupResult(3, 0, 0));
    }

    @Test
    void should_delete_final_and_staging_objects_and_records_of_deleting_uploads_when_cleaning_up() {
        // given
        given(imageUploadRepository.markExpiredAsDeleting(any(), eq(500))).willReturn(0);
        given(imageUploadRepository.findByStatusOrderByIdAsc(ImageUploadStatus.DELETING, Limit.of(500)))
                .willReturn(List.of(upload(1L, "posts/2026/12/a.webp"), upload(2L, "posts/2026/12/b.webp")));
        given(imageUploadRepository.deleteRecord(1L)).willReturn(1);
        given(imageUploadRepository.deleteRecord(2L)).willReturn(1);

        // when
        CleanupResult result = imageUploadCleanupService.cleanUp();

        // then
        verify(imageStorage).delete("posts/2026/12/a.webp");
        verify(imageStorage).delete("incoming/a");
        verify(imageStorage).delete("posts/2026/12/b.webp");
        verify(imageStorage).delete("incoming/b");
        assertThat(result.purged()).isEqualTo(2);
    }

    @Test
    void should_delete_staging_objects_older_than_24_hours_up_to_500_when_cleaning_up() {
        // given
        given(imageUploadRepository.findByStatusOrderByIdAsc(ImageUploadStatus.DELETING, Limit.of(500)))
                .willReturn(List.of());
        given(imageStorage.deleteObjectsOlderThan(eq("incoming/"), any(), eq(500))).willReturn(4);
        Instant before = Instant.now().minus(Duration.ofHours(24));

        // when
        CleanupResult result = imageUploadCleanupService.cleanUp();

        // then
        ArgumentCaptor<Instant> captor = ArgumentCaptor.forClass(Instant.class);
        verify(imageStorage).deleteObjectsOlderThan(eq("incoming/"), captor.capture(), eq(500));
        assertThat(captor.getValue()).isBetween(before, Instant.now().minus(Duration.ofHours(24)));
        assertThat(result.stagingDeleted()).isEqualTo(4);
    }

    @Test
    void should_keep_record_and_continue_when_object_deletion_fails() {
        // given
        willThrow(new RuntimeException("R2 unavailable")).given(imageStorage).delete("posts/2026/12/a.webp");
        given(imageUploadRepository.deleteRecord(2L)).willReturn(1);

        // when
        int purged = imageUploadCleanupService.purge(
                List.of(upload(1L, "posts/2026/12/a.webp"), upload(2L, "posts/2026/12/b.webp")));

        // then
        verify(imageUploadRepository, never()).deleteRecord(1L);
        verify(imageUploadRepository).deleteRecord(2L);
        assertThat(purged).isEqualTo(1);
    }

    @Test
    void should_not_count_record_already_deleted_by_other_slot() {
        // given
        given(imageUploadRepository.deleteRecord(1L)).willReturn(0);

        // when
        int purged = imageUploadCleanupService.purge(List.of(upload(1L, "posts/2026/12/a.webp")));

        // then
        assertThat(purged).isZero();
    }

    private static ImageUpload upload(Long id, String objectKey) {
        return ImageUpload.builder()
                .id(id)
                .userId(1L)
                .purpose(UploadPurpose.POST)
                .objectKey(objectKey)
                .contentType("image/webp")
                .status(ImageUploadStatus.DELETING)
                .build();
    }
}
