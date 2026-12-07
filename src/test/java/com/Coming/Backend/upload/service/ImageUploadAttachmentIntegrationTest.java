package com.Coming.Backend.upload.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import com.Coming.Backend.common.exception.ContentImageInvalidException;
import com.Coming.Backend.upload.entity.ImageUpload;
import com.Coming.Backend.upload.entity.ImageUploadStatus;
import com.Coming.Backend.upload.entity.ImageUploadTargetType;
import com.Coming.Backend.upload.entity.UploadPurpose;
import com.Coming.Backend.upload.repository.ImageUploadRepository;
import com.Coming.Backend.upload.storage.ImageStorage;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 업로드 연결·해제를 실제 DB로 확인한다. R2는 mock으로 대체한다.
 */
@SpringBootTest
class ImageUploadAttachmentIntegrationTest {

    private static final Long UPLOADER_ID = 987654321L;
    private static final Long FIRST_POST_ID = 987654001L;
    private static final Long SECOND_POST_ID = 987654002L;

    @Autowired
    private ImageUploadAttachmentService imageUploadAttachmentService;

    @Autowired
    private ImageUploadRepository imageUploadRepository;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @MockitoBean
    private ImageStorage imageStorage;

    private final String objectKey = "posts/2026/12/" + UUID.randomUUID() + ".webp";
    private final String url = "https://img.test/" + objectKey;

    @AfterEach
    void tearDown() {
        imageUploadRepository.findByObjectKey(objectKey).ifPresent(imageUploadRepository::delete);
    }

    @Test
    void should_attach_upload_to_only_one_post_when_two_posts_attach_same_upload_concurrently() throws Exception {
        // given
        ImageUpload upload = saveCompleted();
        given(imageStorage.objectKeyOf(url)).willReturn(Optional.of(objectKey));
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        // when
        List<Future<Boolean>> results;
        try {
            results = List.of(executor.submit(attachAfter(start, FIRST_POST_ID)),
                    executor.submit(attachAfter(start, SECOND_POST_ID)));
            start.countDown();
        } finally {
            executor.shutdown();
        }

        // then
        long succeeded = 0;
        for (Future<Boolean> result : results) {
            succeeded += result.get() ? 1 : 0;
        }
        ImageUpload found = imageUploadRepository.findById(upload.getId()).orElseThrow();
        assertThat(succeeded).isEqualTo(1);
        assertThat(found.getStatus()).isEqualTo(ImageUploadStatus.ATTACHED);
        assertThat(found.getTargetType()).isEqualTo(ImageUploadTargetType.POST);
        assertThat(found.getTargetId()).isIn(FIRST_POST_ID, SECOND_POST_ID);
    }

    @Test
    void should_keep_upload_and_reject_other_post_when_upload_already_attached() {
        // given
        ImageUpload upload = saveCompleted();
        given(imageStorage.objectKeyOf(url)).willReturn(Optional.of(objectKey));
        transactionTemplate.executeWithoutResult(status -> sync(FIRST_POST_ID, List.of(url)));

        // when & then
        assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(status -> sync(SECOND_POST_ID, List.of(url))))
                .isInstanceOf(ContentImageInvalidException.class);
        assertThat(imageUploadRepository.findById(upload.getId()).orElseThrow().getTargetId()).isEqualTo(FIRST_POST_ID);
    }

    @Test
    void should_delete_object_and_record_after_commit_when_image_removed_from_post() {
        // given
        ImageUpload upload = saveCompleted();
        given(imageStorage.objectKeyOf(url)).willReturn(Optional.of(objectKey));
        transactionTemplate.executeWithoutResult(status -> sync(FIRST_POST_ID, List.of(url)));

        // when
        transactionTemplate.executeWithoutResult(status -> sync(FIRST_POST_ID, List.of()));

        // then
        verify(imageStorage).delete(objectKey);
        assertThat(imageUploadRepository.findById(upload.getId())).isEmpty();
    }

    private Callable<Boolean> attachAfter(CountDownLatch start, Long postId) {
        return () -> {
            start.await();
            try {
                transactionTemplate.executeWithoutResult(status -> sync(postId, List.of(url)));
                return true;
            } catch (ContentImageInvalidException e) {
                return false;
            }
        };
    }

    private void sync(Long postId, List<String> urls) {
        imageUploadAttachmentService.sync(ImageUploadTargetType.POST, postId, urls, UploadPurpose.POST, UPLOADER_ID,
                ContentImageInvalidException::new);
    }

    private ImageUpload saveCompleted() {
        return imageUploadRepository.save(ImageUpload.builder()
                .userId(UPLOADER_ID)
                .purpose(UploadPurpose.POST)
                .objectKey(objectKey)
                .contentType("image/webp")
                .status(ImageUploadStatus.COMPLETED)
                .build());
    }
}
