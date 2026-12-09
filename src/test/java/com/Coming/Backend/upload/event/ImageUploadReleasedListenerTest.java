package com.Coming.Backend.upload.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;

import com.Coming.Backend.upload.entity.ImageUpload;
import com.Coming.Backend.upload.entity.ImageUploadStatus;
import com.Coming.Backend.upload.entity.UploadPurpose;
import com.Coming.Backend.upload.repository.ImageUploadRepository;
import com.Coming.Backend.upload.service.ImageUploadCleanupService;
import com.Coming.Backend.upload.storage.ImageStorage;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@ExtendWith({MockitoExtension.class, OutputCaptureExtension.class})
class ImageUploadReleasedListenerTest {

    @InjectMocks
    private ImageUploadReleasedListener imageUploadReleasedListener;

    @Mock
    private ImageUploadRepository imageUploadRepository;

    @Mock
    private ImageUploadCleanupService imageUploadCleanupService;

    @Mock
    private ImageStorage imageStorage;

    @Test
    void should_delete_object_when_unrecorded_image_released() {
        // given
        UnrecordedImageReleasedEvent event = new UnrecordedImageReleasedEvent("concerts/posters/data/7/a.jpg");

        // when
        imageUploadReleasedListener.onUnrecordedReleased(event);

        // then
        verify(imageStorage).delete("concerts/posters/data/7/a.jpg");
    }

    @Test
    void should_not_throw_when_unrecorded_object_deletion_fails() {
        // given
        willThrow(new RuntimeException("R2 unavailable")).given(imageStorage).delete("concerts/posters/data/7/a.jpg");

        // when & then
        assertThatCode(() -> imageUploadReleasedListener.onUnrecordedReleased(
                new UnrecordedImageReleasedEvent("concerts/posters/data/7/a.jpg")))
                .doesNotThrowAnyException();
    }

    @Test
    void should_log_error_with_object_key_when_unrecorded_object_deletion_fails(CapturedOutput output) {
        // given
        willThrow(new RuntimeException("R2 unavailable")).given(imageStorage).delete("concerts/posters/data/7/a.jpg");

        // when
        imageUploadReleasedListener.onUnrecordedReleased(new UnrecordedImageReleasedEvent("concerts/posters/data/7/a.jpg"));

        // then
        assertThat(output.getOut()).contains("ERROR").contains("concerts/posters/data/7/a.jpg");
    }

    @Test
    void should_purge_deleting_uploads_when_released_event_received() {
        // given
        List<ImageUpload> deleting = List.of(ImageUpload.builder()
                .id(1L)
                .userId(1L)
                .purpose(UploadPurpose.POST)
                .objectKey("posts/a.webp")
                .contentType("image/webp")
                .status(ImageUploadStatus.DELETING)
                .build());
        given(imageUploadRepository.findByIdInAndStatus(List.of(1L, 2L), ImageUploadStatus.DELETING)).willReturn(deleting);

        // when
        imageUploadReleasedListener.onReleased(new ImageUploadReleasedEvent(List.of(1L, 2L)));

        // then
        verify(imageUploadCleanupService).purge(deleting);
    }

    @Test
    void should_not_throw_when_lookup_fails_after_commit() {
        // given
        given(imageUploadRepository.findByIdInAndStatus(List.of(1L), ImageUploadStatus.DELETING))
                .willThrow(new RuntimeException("DB unavailable"));

        // when & then
        assertThatCode(() -> imageUploadReleasedListener.onReleased(new ImageUploadReleasedEvent(List.of(1L))))
                .doesNotThrowAnyException();
    }

    @Test
    void should_run_after_commit_outside_transaction_when_annotation_inspected() throws Exception {
        // given
        var method = ImageUploadReleasedListener.class.getMethod("onReleased", ImageUploadReleasedEvent.class);

        // when
        TransactionalEventListener listener = method.getAnnotation(TransactionalEventListener.class);
        Transactional transactional = method.getAnnotation(Transactional.class);

        // then
        assertThat(listener.phase()).isEqualTo(TransactionPhase.AFTER_COMMIT);
        assertThat(transactional.propagation()).isEqualTo(Propagation.NOT_SUPPORTED);
    }
}
