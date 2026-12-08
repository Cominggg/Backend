package com.Coming.Backend.upload.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.Coming.Backend.common.exception.InvalidInputException;
import com.Coming.Backend.upload.entity.ImageUpload;
import com.Coming.Backend.upload.entity.ImageUploadStatus;
import com.Coming.Backend.upload.entity.ImageUploadTargetType;
import com.Coming.Backend.upload.entity.UploadPurpose;
import com.Coming.Backend.upload.event.ImageUploadReleasedEvent;
import com.Coming.Backend.upload.event.UnrecordedImageReleasedEvent;
import com.Coming.Backend.upload.repository.ImageUploadRepository;
import com.Coming.Backend.upload.service.ImageUploadAttachmentService.AttachmentPlan;
import com.Coming.Backend.upload.storage.ImageStorage;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
class ImageUploadAttachmentServiceTest {

    private static final String BASE_URL = "https://img.comingg.com/";
    private static final Long USER_ID = 1L;
    private static final Long OTHER_USER_ID = 2L;
    private static final Long POST_ID = 10L;
    private static final ImageUploadTargetType TARGET = ImageUploadTargetType.POST;
    private static final String NEW_KEY = "posts/2026/12/new.webp";
    private static final String KEPT_KEY = "posts/2026/12/kept.webp";
    private static final String REMOVED_KEY = "posts/2026/12/removed.webp";
    private static final String EXTERNAL_URL = "http://www.kopis.or.kr/upload/poster.jpg";

    @InjectMocks
    private ImageUploadAttachmentService imageUploadAttachmentService;

    @Mock
    private ImageUploadRepository imageUploadRepository;

    @Mock
    private ImageStorage imageStorage;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private UserUploadOpenPolicy userUploadOpenPolicy;

    @BeforeEach
    void setUp() {
        lenient().when(userUploadOpenPolicy.isOpen()).thenReturn(true);
    }

    // -------------------------------------------------------------------------
    // plan
    // -------------------------------------------------------------------------

    @Test
    void should_plan_new_kept_and_released_uploads_when_content_changes() {
        // given
        stubKey(NEW_KEY);
        stubKey(KEPT_KEY);
        given(imageUploadRepository.findByTargetTypeAndTargetIdAndStatus(TARGET, POST_ID, ImageUploadStatus.ATTACHED))
                .willReturn(List.of(upload(2L, KEPT_KEY, OTHER_USER_ID, ImageUploadStatus.ATTACHED),
                        upload(3L, REMOVED_KEY, USER_ID, ImageUploadStatus.ATTACHED)));
        given(imageUploadRepository.findByObjectKey(NEW_KEY))
                .willReturn(Optional.of(upload(1L, NEW_KEY, USER_ID, ImageUploadStatus.COMPLETED)));

        // when
        AttachmentPlan plan = imageUploadAttachmentService.plan(TARGET, POST_ID,
                List.of(BASE_URL + NEW_KEY, BASE_URL + KEPT_KEY), UploadPurpose.POST, USER_ID, InvalidInputException::new);

        // then
        assertThat(plan.newUploadIds()).containsExactly(1L);
        assertThat(plan.releasedUploadIds()).containsExactly(3L);
    }

    @Test
    void should_not_look_up_attached_uploads_when_target_is_new() {
        // given
        stubKey(NEW_KEY);
        given(imageUploadRepository.findByObjectKey(NEW_KEY))
                .willReturn(Optional.of(upload(1L, NEW_KEY, USER_ID, ImageUploadStatus.COMPLETED)));

        // when
        AttachmentPlan plan = imageUploadAttachmentService.plan(TARGET, null,
                List.of(BASE_URL + NEW_KEY), UploadPurpose.POST, USER_ID, InvalidInputException::new);

        // then
        assertThat(plan.newUploadIds()).containsExactly(1L);
        assertThat(plan.releasedUploadIds()).isEmpty();
        verify(imageUploadRepository, never()).findByTargetTypeAndTargetIdAndStatus(any(), any(), any());
    }

    @Test
    void should_throw_when_url_is_not_public_image_url() {
        // given
        given(imageStorage.objectKeyOf(EXTERNAL_URL)).willReturn(Optional.empty());

        // when & then
        assertThatThrownBy(() -> imageUploadAttachmentService.plan(TARGET, null, List.of(EXTERNAL_URL),
                UploadPurpose.POST, USER_ID, InvalidInputException::new))
                .isInstanceOf(InvalidInputException.class);
    }

    @Test
    void should_throw_when_upload_record_not_found() {
        // given
        stubKey(NEW_KEY);
        given(imageUploadRepository.findByObjectKey(NEW_KEY)).willReturn(Optional.empty());

        // when & then
        assertThatThrownBy(() -> planNew(UploadPurpose.POST, USER_ID)).isInstanceOf(InvalidInputException.class);
    }

    @Test
    void should_throw_when_new_upload_belongs_to_other_user() {
        // given
        stubKey(NEW_KEY);
        given(imageUploadRepository.findByObjectKey(NEW_KEY))
                .willReturn(Optional.of(upload(1L, NEW_KEY, OTHER_USER_ID, ImageUploadStatus.COMPLETED)));

        // when & then
        assertThatThrownBy(() -> planNew(UploadPurpose.POST, USER_ID)).isInstanceOf(InvalidInputException.class);
    }

    @Test
    void should_throw_when_purpose_differs() {
        // given
        stubKey(NEW_KEY);
        given(imageUploadRepository.findByObjectKey(NEW_KEY))
                .willReturn(Optional.of(upload(1L, NEW_KEY, USER_ID, ImageUploadStatus.COMPLETED)));

        // when & then
        assertThatThrownBy(() -> planNew(UploadPurpose.PROFILE, USER_ID)).isInstanceOf(InvalidInputException.class);
    }

    @Test
    void should_throw_when_upload_attached_elsewhere() {
        // given
        stubKey(NEW_KEY);
        given(imageUploadRepository.findByObjectKey(NEW_KEY))
                .willReturn(Optional.of(upload(1L, NEW_KEY, USER_ID, ImageUploadStatus.ATTACHED)));

        // when & then
        assertThatThrownBy(() -> planNew(UploadPurpose.POST, USER_ID)).isInstanceOf(InvalidInputException.class);
    }

    @Test
    void should_throw_when_upload_not_completed() {
        // given
        stubKey(NEW_KEY);
        given(imageUploadRepository.findByObjectKey(NEW_KEY))
                .willReturn(Optional.of(upload(1L, NEW_KEY, USER_ID, ImageUploadStatus.PENDING)));

        // when & then
        assertThatThrownBy(() -> planNew(UploadPurpose.POST, USER_ID)).isInstanceOf(InvalidInputException.class);
    }

    @Test
    void should_throw_when_member_photo_newly_attached_before_open_time() {
        // given
        stubKey(NEW_KEY);
        given(imageUploadRepository.findByObjectKey(NEW_KEY))
                .willReturn(Optional.of(upload(1L, NEW_KEY, USER_ID, ImageUploadStatus.COMPLETED)));
        given(userUploadOpenPolicy.isOpen()).willReturn(false);

        // when & then
        assertThatThrownBy(() -> planNew(UploadPurpose.POST, USER_ID)).isInstanceOf(InvalidInputException.class);
    }

    @Test
    void should_keep_attached_member_photo_when_content_saved_before_open_time() {
        // given
        stubKey(KEPT_KEY);
        given(imageUploadRepository.findByTargetTypeAndTargetIdAndStatus(TARGET, POST_ID, ImageUploadStatus.ATTACHED))
                .willReturn(List.of(upload(2L, KEPT_KEY, USER_ID, ImageUploadStatus.ATTACHED)));
        lenient().when(userUploadOpenPolicy.isOpen()).thenReturn(false);

        // when
        AttachmentPlan plan = imageUploadAttachmentService.plan(TARGET, POST_ID, List.of(BASE_URL + KEPT_KEY),
                UploadPurpose.POST, USER_ID, InvalidInputException::new);

        // then
        assertThat(plan.newUploadIds()).isEmpty();
        assertThat(plan.releasedUploadIds()).isEmpty();
    }

    @Test
    void should_attach_admin_photo_when_member_photo_not_open_yet() {
        // given
        stubKey(NEW_KEY);
        given(imageUploadRepository.findByObjectKey(NEW_KEY)).willReturn(Optional.of(ImageUpload.builder()
                .id(1L).userId(USER_ID).purpose(UploadPurpose.NOTICE).objectKey(NEW_KEY)
                .contentType("image/webp").status(ImageUploadStatus.COMPLETED).build()));
        lenient().when(userUploadOpenPolicy.isOpen()).thenReturn(false);

        // when
        AttachmentPlan plan = imageUploadAttachmentService.plan(ImageUploadTargetType.NOTICE, null,
                List.of(BASE_URL + NEW_KEY), UploadPurpose.NOTICE, USER_ID, InvalidInputException::new);

        // then
        assertThat(plan.newUploadIds()).containsExactly(1L);
    }

    @Test
    void should_plan_once_when_same_url_repeated() {
        // given
        stubKey(NEW_KEY);
        given(imageUploadRepository.findByObjectKey(NEW_KEY))
                .willReturn(Optional.of(upload(1L, NEW_KEY, USER_ID, ImageUploadStatus.COMPLETED)));

        // when
        AttachmentPlan plan = imageUploadAttachmentService.plan(TARGET, null,
                List.of(BASE_URL + NEW_KEY, BASE_URL + NEW_KEY), UploadPurpose.POST, USER_ID, InvalidInputException::new);

        // then
        assertThat(plan.newUploadIds()).containsExactly(1L);
    }

    // -------------------------------------------------------------------------
    // apply
    // -------------------------------------------------------------------------

    @Test
    void should_attach_new_and_release_removed_uploads_when_plan_applied() {
        // given
        AttachmentPlan plan = new AttachmentPlan(TARGET, List.of(1L), List.of(3L), InvalidInputException::new);
        given(imageUploadRepository.markAttached(eq(1L), eq(TARGET), eq(POST_ID), any())).willReturn(1);

        // when
        imageUploadAttachmentService.apply(plan, POST_ID);

        // then
        verify(imageUploadRepository).markDeletingAttached(List.of(3L));
        verify(eventPublisher).publishEvent(new ImageUploadReleasedEvent(List.of(3L)));
    }

    @Test
    void should_mark_attached_in_ascending_id_order_when_content_order_differs() {
        // given
        AttachmentPlan plan = new AttachmentPlan(TARGET, List.of(3L, 1L, 2L), List.of(), InvalidInputException::new);
        given(imageUploadRepository.markAttached(anyLong(), eq(TARGET), eq(POST_ID), any())).willReturn(1);

        // when
        imageUploadAttachmentService.apply(plan, POST_ID);

        // then
        InOrder order = inOrder(imageUploadRepository);
        order.verify(imageUploadRepository).markAttached(eq(1L), eq(TARGET), eq(POST_ID), any());
        order.verify(imageUploadRepository).markAttached(eq(2L), eq(TARGET), eq(POST_ID), any());
        order.verify(imageUploadRepository).markAttached(eq(3L), eq(TARGET), eq(POST_ID), any());
    }

    @Test
    void should_throw_and_not_release_when_upload_attached_concurrently() {
        // given
        AttachmentPlan plan = new AttachmentPlan(TARGET, List.of(1L), List.of(3L), InvalidInputException::new);
        given(imageUploadRepository.markAttached(eq(1L), eq(TARGET), eq(POST_ID), any())).willReturn(0);

        // when & then
        assertThatThrownBy(() -> imageUploadAttachmentService.apply(plan, POST_ID))
                .isInstanceOf(InvalidInputException.class);
        verify(imageUploadRepository, never()).markDeletingAttached(any());
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void should_not_publish_event_when_nothing_released() {
        // given
        AttachmentPlan plan = new AttachmentPlan(TARGET, List.of(), List.of(), InvalidInputException::new);

        // when
        imageUploadAttachmentService.apply(plan, POST_ID);

        // then
        verify(imageUploadRepository, never()).markAttached(anyLong(), any(), any(), any());
        verify(imageUploadRepository, never()).markDeletingAttached(any());
        verifyNoInteractions(eventPublisher);
    }

    // -------------------------------------------------------------------------
    // releaseAll
    // -------------------------------------------------------------------------

    @Test
    void should_release_all_attached_uploads_of_target() {
        // given
        given(imageUploadRepository.findByTargetTypeAndTargetIdAndStatus(TARGET, POST_ID, ImageUploadStatus.ATTACHED))
                .willReturn(List.of(upload(2L, KEPT_KEY, USER_ID, ImageUploadStatus.ATTACHED)));

        // when
        imageUploadAttachmentService.releaseAll(TARGET, POST_ID);

        // then
        verify(imageUploadRepository).markDeletingAttached(List.of(2L));
        verify(eventPublisher).publishEvent(new ImageUploadReleasedEvent(List.of(2L)));
    }

    @Test
    void should_do_nothing_when_target_has_no_attached_upload() {
        // given
        given(imageUploadRepository.findByTargetTypeAndTargetIdAndStatus(TARGET, POST_ID, ImageUploadStatus.ATTACHED))
                .willReturn(List.of());

        // when
        imageUploadAttachmentService.releaseAll(TARGET, POST_ID);

        // then
        verify(imageUploadRepository, never()).markDeletingAttached(any());
        verifyNoInteractions(eventPublisher);
    }

    // -------------------------------------------------------------------------
    // releaseUnrecorded
    // -------------------------------------------------------------------------

    @Test
    void should_publish_object_delete_when_unrecorded_object_under_prefix() {
        // given
        String dataKey = "concerts/posters/data/7/abc.jpg";
        stubKey(dataKey);
        given(imageUploadRepository.findByObjectKey(dataKey)).willReturn(Optional.empty());

        // when
        imageUploadAttachmentService.releaseUnrecorded(BASE_URL + dataKey, "concerts/posters/");

        // then
        verify(eventPublisher).publishEvent(new UnrecordedImageReleasedEvent(dataKey));
    }

    @Test
    void should_not_delete_object_when_upload_record_exists() {
        // given
        String uploadKey = "concerts/posters/2026/12/abc.jpg";
        stubKey(uploadKey);
        given(imageUploadRepository.findByObjectKey(uploadKey))
                .willReturn(Optional.of(upload(1L, uploadKey, USER_ID, ImageUploadStatus.DELETING)));

        // when
        imageUploadAttachmentService.releaseUnrecorded(BASE_URL + uploadKey, "concerts/posters/");

        // then
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void should_not_delete_object_outside_prefix_or_external_url() {
        // given
        stubKey("profiles/2026/12/a.webp");
        given(imageStorage.objectKeyOf(EXTERNAL_URL)).willReturn(Optional.empty());

        // when
        imageUploadAttachmentService.releaseUnrecorded(BASE_URL + "profiles/2026/12/a.webp", "concerts/posters/");
        imageUploadAttachmentService.releaseUnrecorded(EXTERNAL_URL, "concerts/posters/");

        // then
        verifyNoInteractions(eventPublisher, imageUploadRepository);
    }

    private AttachmentPlan planNew(UploadPurpose purpose, Long uploaderId) {
        return imageUploadAttachmentService.plan(TARGET, null, List.of(BASE_URL + NEW_KEY), purpose, uploaderId,
                InvalidInputException::new);
    }

    private void stubKey(String objectKey) {
        given(imageStorage.objectKeyOf(BASE_URL + objectKey)).willReturn(Optional.of(objectKey));
    }

    private static ImageUpload upload(Long id, String objectKey, Long userId, ImageUploadStatus status) {
        return ImageUpload.builder()
                .id(id)
                .userId(userId)
                .purpose(UploadPurpose.POST)
                .objectKey(objectKey)
                .contentType("image/webp")
                .status(status)
                .build();
    }
}
