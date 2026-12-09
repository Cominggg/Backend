package com.Coming.Backend.upload.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.Coming.Backend.upload.entity.ImageUpload;
import com.Coming.Backend.upload.entity.ImageUploadStatus;
import com.Coming.Backend.upload.entity.ImageUploadTargetType;
import com.Coming.Backend.upload.entity.UploadPurpose;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.data.domain.Limit;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class ImageUploadRepositoryTest {

    private static final Long USER_ID = 1L;
    private static final Long OTHER_USER_ID = 2L;

    @Autowired
    private ImageUploadRepository imageUploadRepository;

    @Autowired
    private TestEntityManager entityManager;

    // -------------------------------------------------------------------------
    // countByUserIdAndCreatedAtAfter
    // -------------------------------------------------------------------------

    @Test
    void should_count_only_uploads_of_user_created_within_window() {
        // given
        save(USER_ID, ImageUploadStatus.PENDING);
        save(USER_ID, ImageUploadStatus.ATTACHED);
        ImageUpload old = save(USER_ID, ImageUploadStatus.COMPLETED);
        save(OTHER_USER_ID, ImageUploadStatus.PENDING);
        setCreatedAt(old, LocalDateTime.now().minusHours(25));

        // when
        long count = imageUploadRepository.countByUserIdAndCreatedAtAfter(USER_ID, LocalDateTime.now().minusHours(24));

        // then
        assertThat(count).isEqualTo(2);
    }

    // -------------------------------------------------------------------------
    // markCompleted / markAttached / markDeletingAttached
    // -------------------------------------------------------------------------

    @Test
    void should_mark_completed_with_size_when_upload_pending() {
        // given
        ImageUpload upload = save(USER_ID, ImageUploadStatus.PENDING);

        // when
        int updated = imageUploadRepository.markCompleted(upload.getId(), 482113L, LocalDateTime.now());

        // then
        ImageUpload found = reload(upload);
        assertThat(updated).isEqualTo(1);
        assertThat(found.getStatus()).isEqualTo(ImageUploadStatus.COMPLETED);
        assertThat(found.getSizeBytes()).isEqualTo(482113L);
        assertThat(found.getCompletedAt()).isNotNull();
    }

    @Test
    void should_not_mark_completed_when_upload_is_deleting() {
        // given
        ImageUpload upload = save(USER_ID, ImageUploadStatus.DELETING);

        // when
        int updated = imageUploadRepository.markCompleted(upload.getId(), 482113L, LocalDateTime.now());

        // then
        assertThat(updated).isZero();
        assertThat(reload(upload).getStatus()).isEqualTo(ImageUploadStatus.DELETING);
    }

    @Test
    void should_mark_attached_when_upload_completed() {
        // given
        ImageUpload upload = save(USER_ID, ImageUploadStatus.COMPLETED);

        // when
        int updated = imageUploadRepository.markAttached(upload.getId(), ImageUploadTargetType.POST, 10L, LocalDateTime.now());

        // then
        ImageUpload found = reload(upload);
        assertThat(updated).isEqualTo(1);
        assertThat(found.getStatus()).isEqualTo(ImageUploadStatus.ATTACHED);
        assertThat(found.getAttachedAt()).isNotNull();
        assertThat(found.getTargetType()).isEqualTo(ImageUploadTargetType.POST);
        assertThat(found.getTargetId()).isEqualTo(10L);
    }

    @Test
    void should_not_mark_attached_when_upload_already_attached() {
        // given
        ImageUpload upload = save(USER_ID, ImageUploadStatus.ATTACHED);

        // when
        int updated = imageUploadRepository.markAttached(upload.getId(), ImageUploadTargetType.POST, 10L, LocalDateTime.now());

        // then
        assertThat(updated).isZero();
    }

    @Test
    void should_find_only_uploads_attached_to_target() {
        // given
        ImageUpload attached = save(USER_ID, ImageUploadStatus.ATTACHED);
        imageUploadRepository.markAttached(save(USER_ID, ImageUploadStatus.COMPLETED).getId(),
                ImageUploadTargetType.POST, 11L, LocalDateTime.now());
        ImageUpload completed = save(USER_ID, ImageUploadStatus.COMPLETED);
        imageUploadRepository.markAttached(completed.getId(), ImageUploadTargetType.POST, 10L, LocalDateTime.now());
        entityManager.clear();

        // when
        List<ImageUpload> found = imageUploadRepository.findByTargetTypeAndTargetIdAndStatus(
                ImageUploadTargetType.POST, 10L, ImageUploadStatus.ATTACHED);

        // then
        assertThat(found).extracting(ImageUpload::getId).containsExactly(completed.getId())
                .doesNotContain(attached.getId());
    }

    @Test
    void should_mark_deleting_only_attached_uploads_when_released() {
        // given
        ImageUpload attached = save(USER_ID, ImageUploadStatus.ATTACHED);
        ImageUpload completed = save(USER_ID, ImageUploadStatus.COMPLETED);

        // when
        int updated = imageUploadRepository.markDeletingAttached(List.of(attached.getId(), completed.getId()));

        // then
        assertThat(updated).isEqualTo(1);
        assertThat(reload(attached).getStatus()).isEqualTo(ImageUploadStatus.DELETING);
        assertThat(reload(completed).getStatus()).isEqualTo(ImageUploadStatus.COMPLETED);
    }

    // -------------------------------------------------------------------------
    // markExpiredAsDeleting
    // -------------------------------------------------------------------------

    @Test
    void should_mark_only_expired_pending_and_completed_uploads_as_deleting() {
        // given
        LocalDateTime expired = LocalDateTime.now().minusHours(25);
        ImageUpload expiredPending = setCreatedAt(save(USER_ID, ImageUploadStatus.PENDING), expired);
        ImageUpload expiredCompleted = setCreatedAt(save(USER_ID, ImageUploadStatus.COMPLETED), expired);
        ImageUpload expiredAttached = setCreatedAt(save(USER_ID, ImageUploadStatus.ATTACHED), expired);
        ImageUpload recentPending = save(USER_ID, ImageUploadStatus.PENDING);

        // when
        int updated = imageUploadRepository.markExpiredAsDeleting(LocalDateTime.now().minusHours(24), 500);

        // then
        assertThat(updated).isEqualTo(2);
        assertThat(reload(expiredPending).getStatus()).isEqualTo(ImageUploadStatus.DELETING);
        assertThat(reload(expiredCompleted).getStatus()).isEqualTo(ImageUploadStatus.DELETING);
        assertThat(reload(expiredAttached).getStatus()).isEqualTo(ImageUploadStatus.ATTACHED);
        assertThat(reload(recentPending).getStatus()).isEqualTo(ImageUploadStatus.PENDING);
    }

    @Test
    void should_mark_at_most_limit_uploads_when_more_expired_than_limit() {
        // given
        LocalDateTime expired = LocalDateTime.now().minusHours(25);
        for (int i = 0; i < 3; i++) {
            setCreatedAt(save(USER_ID, ImageUploadStatus.PENDING), expired);
        }

        // when
        int updated = imageUploadRepository.markExpiredAsDeleting(LocalDateTime.now().minusHours(24), 2);

        // then
        assertThat(updated).isEqualTo(2);
    }

    // -------------------------------------------------------------------------
    // findByStatusOrderByIdAsc / deleteRecord
    // -------------------------------------------------------------------------

    @Test
    void should_return_deleting_uploads_in_id_order_up_to_limit() {
        // given
        ImageUpload first = save(USER_ID, ImageUploadStatus.DELETING);
        ImageUpload second = save(USER_ID, ImageUploadStatus.DELETING);
        save(USER_ID, ImageUploadStatus.DELETING);
        save(USER_ID, ImageUploadStatus.ATTACHED);

        // when
        List<ImageUpload> found = imageUploadRepository.findByStatusOrderByIdAsc(ImageUploadStatus.DELETING, Limit.of(2));

        // then
        assertThat(found).extracting(ImageUpload::getId).containsExactly(first.getId(), second.getId());
    }

    @Test
    void should_return_zero_without_exception_when_record_already_deleted() {
        // given
        ImageUpload upload = save(USER_ID, ImageUploadStatus.DELETING);

        // when
        int firstDeleted = imageUploadRepository.deleteRecord(upload.getId());
        int secondDeleted = imageUploadRepository.deleteRecord(upload.getId());

        // then
        assertThat(firstDeleted).isEqualTo(1);
        assertThat(secondDeleted).isZero();
        entityManager.clear();
        assertThat(imageUploadRepository.findById(upload.getId())).isEmpty();
    }

    private ImageUpload save(Long userId, ImageUploadStatus status) {
        ImageUpload upload = ImageUpload.builder()
                .userId(userId)
                .purpose(UploadPurpose.POST)
                .objectKey("posts/2026/12/" + UUID.randomUUID() + ".webp")
                .contentType("image/webp")
                .status(status)
                .build();
        return entityManager.persistAndFlush(upload);
    }

    private ImageUpload setCreatedAt(ImageUpload upload, LocalDateTime createdAt) {
        entityManager.getEntityManager()
                .createNativeQuery("UPDATE image_upload SET created_at = :createdAt WHERE id = :id")
                .setParameter("createdAt", createdAt)
                .setParameter("id", upload.getId())
                .executeUpdate();
        return upload;
    }

    private ImageUpload reload(ImageUpload upload) {
        entityManager.clear();
        return imageUploadRepository.findById(upload.getId()).orElseThrow();
    }
}
