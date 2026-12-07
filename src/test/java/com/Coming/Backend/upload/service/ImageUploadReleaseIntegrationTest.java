package com.Coming.Backend.upload.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.Coming.Backend.upload.entity.ImageUpload;
import com.Coming.Backend.upload.entity.ImageUploadStatus;
import com.Coming.Backend.upload.entity.UploadPurpose;
import com.Coming.Backend.upload.repository.ImageUploadRepository;
import com.Coming.Backend.upload.storage.ImageStorage;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 도메인 트랜잭션이 커밋된 뒤(AFTER_COMMIT) 리스너가 객체와 기록을 실제로 지우는지 실제 DB로 확인한다.
 * R2는 mock으로 대체한다.
 */
@SpringBootTest
class ImageUploadReleaseIntegrationTest {

    private static final String URL_PREFIX = "https://img.test/";

    @Autowired
    private ImageUploadAttachmentService imageUploadAttachmentService;

    @Autowired
    private ImageUploadRepository imageUploadRepository;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @MockitoBean
    private ImageStorage imageStorage;

    private final String objectKey = "posts/2026/12/" + UUID.randomUUID() + ".webp";

    @AfterEach
    void tearDown() {
        imageUploadRepository.findByObjectKey(objectKey).ifPresent(imageUploadRepository::delete);
    }

    @Test
    void should_delete_object_and_record_after_commit_when_attached_upload_released() {
        // given
        ImageUpload upload = saveAttached();
        given(imageStorage.objectKeyOf(URL_PREFIX + objectKey)).willReturn(Optional.of(objectKey));

        // when
        transactionTemplate.executeWithoutResult(status ->
                imageUploadAttachmentService.release(List.of(URL_PREFIX + objectKey)));

        // then
        verify(imageStorage).delete(objectKey);
        assertThat(imageUploadRepository.findById(upload.getId())).isEmpty();
    }

    @Test
    void should_keep_attached_and_not_delete_object_when_domain_transaction_rolls_back() {
        // given
        ImageUpload upload = saveAttached();
        given(imageStorage.objectKeyOf(URL_PREFIX + objectKey)).willReturn(Optional.of(objectKey));

        // when
        transactionTemplate.executeWithoutResult(status -> {
            imageUploadAttachmentService.release(List.of(URL_PREFIX + objectKey));
            status.setRollbackOnly();
        });

        // then
        verify(imageStorage, never()).delete(objectKey);
        assertThat(imageUploadRepository.findById(upload.getId()))
                .get().extracting(ImageUpload::getStatus).isEqualTo(ImageUploadStatus.ATTACHED);
    }

    @Test
    void should_leave_deleting_record_for_batch_when_object_deletion_fails_after_commit() {
        // given
        ImageUpload upload = saveAttached();
        given(imageStorage.objectKeyOf(URL_PREFIX + objectKey)).willReturn(Optional.of(objectKey));
        willThrow(new RuntimeException("R2 unavailable")).given(imageStorage).delete(objectKey);

        // when
        transactionTemplate.executeWithoutResult(status ->
                imageUploadAttachmentService.release(List.of(URL_PREFIX + objectKey)));

        // then
        assertThat(imageUploadRepository.findById(upload.getId()))
                .get().extracting(ImageUpload::getStatus).isEqualTo(ImageUploadStatus.DELETING);
    }

    private ImageUpload saveAttached() {
        return imageUploadRepository.save(ImageUpload.builder()
                .userId(1L)
                .purpose(UploadPurpose.POST)
                .objectKey(objectKey)
                .contentType("image/webp")
                .status(ImageUploadStatus.ATTACHED)
                .build());
    }
}
