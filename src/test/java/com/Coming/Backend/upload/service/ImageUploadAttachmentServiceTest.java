package com.Coming.Backend.upload.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.Coming.Backend.common.exception.BusinessException;
import com.Coming.Backend.common.exception.ErrorCode;
import com.Coming.Backend.upload.entity.ImageUpload;
import com.Coming.Backend.upload.entity.ImageUploadStatus;
import com.Coming.Backend.upload.entity.UploadPurpose;
import com.Coming.Backend.upload.event.ImageUploadReleasedEvent;
import com.Coming.Backend.upload.repository.ImageUploadRepository;
import com.Coming.Backend.upload.storage.ImageStorage;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
class ImageUploadAttachmentServiceTest {

    private static final Long USER_ID = 1L;
    private static final Long OTHER_USER_ID = 2L;
    private static final Long UPLOAD_ID = 1024L;
    private static final String OBJECT_KEY = "posts/2026/12/3f2a.webp";
    private static final String URL = "https://img.comingg.com/" + OBJECT_KEY;
    private static final String EXTERNAL_URL = "http://www.kopis.or.kr/upload/poster.jpg";

    @InjectMocks
    private ImageUploadAttachmentService imageUploadAttachmentService;

    @Mock
    private ImageUploadRepository imageUploadRepository;

    @Mock
    private ImageStorage imageStorage;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    // -------------------------------------------------------------------------
    // attach
    // -------------------------------------------------------------------------

    @Test
    void should_mark_attached_when_owner_attaches_completed_upload_with_same_purpose() {
        // given
        given(imageStorage.objectKeyOf(URL)).willReturn(Optional.of(OBJECT_KEY));
        given(imageUploadRepository.findByObjectKey(OBJECT_KEY)).willReturn(Optional.of(upload(USER_ID, UploadPurpose.POST)));
        given(imageUploadRepository.markAttached(eq(UPLOAD_ID), any())).willReturn(1);

        // when & then
        assertThatCode(() -> imageUploadAttachmentService.attach(USER_ID, URL, UploadPurpose.POST))
                .doesNotThrowAnyException();
        verify(imageUploadRepository).markAttached(eq(UPLOAD_ID), any());
    }

    @Test
    void should_throw_invalid_input_when_url_is_not_public_image_url() {
        // given
        given(imageStorage.objectKeyOf(EXTERNAL_URL)).willReturn(Optional.empty());

        // when & then
        assertThatThrownBy(() -> imageUploadAttachmentService.attach(USER_ID, EXTERNAL_URL, UploadPurpose.POST))
                .isInstanceOf(BusinessException.class)
                .hasMessage(ErrorCode.INVALID_INPUT.getMessage());
    }

    @Test
    void should_throw_invalid_input_when_upload_record_not_found() {
        // given
        given(imageStorage.objectKeyOf(URL)).willReturn(Optional.of(OBJECT_KEY));
        given(imageUploadRepository.findByObjectKey(OBJECT_KEY)).willReturn(Optional.empty());

        // when & then
        assertThatThrownBy(() -> imageUploadAttachmentService.attach(USER_ID, URL, UploadPurpose.POST))
                .isInstanceOf(BusinessException.class)
                .hasMessage(ErrorCode.INVALID_INPUT.getMessage());
    }

    @Test
    void should_throw_invalid_input_when_upload_belongs_to_other_user() {
        // given
        given(imageStorage.objectKeyOf(URL)).willReturn(Optional.of(OBJECT_KEY));
        given(imageUploadRepository.findByObjectKey(OBJECT_KEY)).willReturn(Optional.of(upload(OTHER_USER_ID, UploadPurpose.POST)));

        // when & then
        assertThatThrownBy(() -> imageUploadAttachmentService.attach(USER_ID, URL, UploadPurpose.POST))
                .isInstanceOf(BusinessException.class)
                .hasMessage(ErrorCode.INVALID_INPUT.getMessage());
        verify(imageUploadRepository, never()).markAttached(anyLong(), any());
    }

    @Test
    void should_throw_invalid_input_when_purpose_differs() {
        // given
        given(imageStorage.objectKeyOf(URL)).willReturn(Optional.of(OBJECT_KEY));
        given(imageUploadRepository.findByObjectKey(OBJECT_KEY)).willReturn(Optional.of(upload(USER_ID, UploadPurpose.POST)));

        // when & then
        assertThatThrownBy(() -> imageUploadAttachmentService.attach(USER_ID, URL, UploadPurpose.PROFILE))
                .isInstanceOf(BusinessException.class)
                .hasMessage(ErrorCode.INVALID_INPUT.getMessage());
    }

    @Test
    void should_throw_invalid_input_when_upload_is_not_completed() {
        // given
        given(imageStorage.objectKeyOf(URL)).willReturn(Optional.of(OBJECT_KEY));
        given(imageUploadRepository.findByObjectKey(OBJECT_KEY)).willReturn(Optional.of(upload(USER_ID, UploadPurpose.POST)));
        given(imageUploadRepository.markAttached(eq(UPLOAD_ID), any())).willReturn(0);

        // when & then
        assertThatThrownBy(() -> imageUploadAttachmentService.attach(USER_ID, URL, UploadPurpose.POST))
                .isInstanceOf(BusinessException.class)
                .hasMessage(ErrorCode.INVALID_INPUT.getMessage());
    }

    // -------------------------------------------------------------------------
    // release
    // -------------------------------------------------------------------------

    @Test
    void should_mark_deleting_and_publish_event_when_attached_upload_released() {
        // given
        given(imageStorage.objectKeyOf(URL)).willReturn(Optional.of(OBJECT_KEY));
        given(imageStorage.objectKeyOf(EXTERNAL_URL)).willReturn(Optional.empty());
        given(imageUploadRepository.findByObjectKeyInAndStatus(List.of(OBJECT_KEY), ImageUploadStatus.ATTACHED))
                .willReturn(List.of(upload(USER_ID, UploadPurpose.POST)));

        // when
        imageUploadAttachmentService.release(List.of(URL, EXTERNAL_URL));

        // then
        verify(imageUploadRepository).markDeletingAttached(List.of(UPLOAD_ID));
        verify(eventPublisher).publishEvent(new ImageUploadReleasedEvent(List.of(UPLOAD_ID)));
    }

    @Test
    void should_do_nothing_when_no_released_url_is_public_image_url() {
        // given
        given(imageStorage.objectKeyOf(EXTERNAL_URL)).willReturn(Optional.empty());

        // when
        imageUploadAttachmentService.release(List.of(EXTERNAL_URL));

        // then
        verifyNoInteractions(imageUploadRepository, eventPublisher);
    }

    @Test
    void should_not_publish_event_when_no_attached_upload_found() {
        // given
        given(imageStorage.objectKeyOf(URL)).willReturn(Optional.of(OBJECT_KEY));
        given(imageUploadRepository.findByObjectKeyInAndStatus(List.of(OBJECT_KEY), ImageUploadStatus.ATTACHED))
                .willReturn(List.of());

        // when
        imageUploadAttachmentService.release(List.of(URL));

        // then
        verify(imageUploadRepository, never()).markDeletingAttached(any());
        verifyNoInteractions(eventPublisher);
    }

    private static ImageUpload upload(Long userId, UploadPurpose purpose) {
        return ImageUpload.builder()
                .id(UPLOAD_ID)
                .userId(userId)
                .purpose(purpose)
                .objectKey(OBJECT_KEY)
                .contentType("image/webp")
                .status(ImageUploadStatus.COMPLETED)
                .build();
    }
}
