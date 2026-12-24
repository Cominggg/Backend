package com.Coming.Backend.upload.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.Coming.Backend.auth.entity.User;
import com.Coming.Backend.auth.entity.UserRole;
import com.Coming.Backend.auth.entity.UserStatus;
import com.Coming.Backend.auth.exception.UserSuspendedException;
import com.Coming.Backend.auth.repository.UserRepository;
import com.Coming.Backend.auth.service.UserStatusValidator;
import com.Coming.Backend.common.exception.BusinessException;
import com.Coming.Backend.common.exception.ErrorCode;
import com.Coming.Backend.upload.dto.UploadCompleteResponse;
import com.Coming.Backend.upload.dto.UploadCreateRequest;
import com.Coming.Backend.upload.dto.UploadCreateResponse;
import com.Coming.Backend.upload.entity.ImageContentType;
import com.Coming.Backend.upload.entity.ImageUpload;
import com.Coming.Backend.upload.entity.ImageUploadStatus;
import com.Coming.Backend.upload.entity.UploadPurpose;
import com.Coming.Backend.upload.repository.ImageUploadRepository;
import com.Coming.Backend.upload.service.ImageMetadataStripper.MalformedImageException;
import com.Coming.Backend.upload.storage.ImageStorage;
import com.Coming.Backend.upload.storage.PresignedUpload;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import software.amazon.awssdk.core.exception.ApiCallAttemptTimeoutException;
import software.amazon.awssdk.core.exception.ApiCallTimeoutException;
import software.amazon.awssdk.services.s3.model.S3Exception;

@ExtendWith(MockitoExtension.class)
class ImageUploadServiceTest {

    private static final Long USER_ID = 1L;
    private static final Long OTHER_USER_ID = 2L;
    private static final Long UPLOAD_ID = 1024L;
    private static final String OBJECT_KEY = "posts/2026/12/3f2a.webp";
    private static final String STAGING_KEY = "incoming/3f2a";
    private static final String PUBLIC_URL = "https://img.comingg.com/" + OBJECT_KEY;
    private static final long TWO_MB = 2L * 1024 * 1024;
    private static final long TEN_MB = 10L * 1024 * 1024;
    private static final byte[] CONTENT = {1, 2, 3, 4};
    private static final byte[] STRIPPED = {1, 2};

    @InjectMocks
    private ImageUploadService imageUploadService;

    @Mock
    private ImageUploadRepository imageUploadRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private UserStatusValidator userStatusValidator;

    @Mock
    private ImageStorage imageStorage;

    @Mock
    private ImageMetadataStripper imageMetadataStripper;

    @Mock
    private UserUploadOpenPolicy userUploadOpenPolicy;

    @BeforeEach
    void setUp() {
        lenient().when(userUploadOpenPolicy.isOpen()).thenReturn(true);
    }

    // -------------------------------------------------------------------------
    // create
    // -------------------------------------------------------------------------

    @Test
    void should_save_pending_upload_and_return_presigned_url_when_valid_request_given() {
        // given
        UploadCreateRequest request = new UploadCreateRequest(UploadPurpose.POST, "image/webp", 482113L);
        given(imageUploadRepository.countByUserIdAndCreatedAtAfter(eq(USER_ID), any())).willReturn(0L);
        given(imageUploadRepository.save(any(ImageUpload.class))).willAnswer(invocation -> withId(invocation.getArgument(0)));
        given(imageStorage.presignPut(anyString(), eq("image/webp"), eq(482113L), eq(ImageUploadService.PRESIGNED_URL_TTL)))
                .willReturn(new PresignedUpload("https://r2.example/put", Instant.parse("2026-12-08T05:10:00.123Z")));

        // when
        UploadCreateResponse response = imageUploadService.create(USER_ID, false, request);

        // then
        ArgumentCaptor<ImageUpload> captor = ArgumentCaptor.forClass(ImageUpload.class);
        verify(imageUploadRepository).save(captor.capture());
        ImageUpload saved = captor.getValue();
        assertThat(saved.getUserId()).isEqualTo(USER_ID);
        assertThat(saved.getStatus()).isEqualTo(ImageUploadStatus.PENDING);
        assertThat(saved.getContentType()).isEqualTo("image/webp");
        assertThat(saved.getObjectKey()).matches("posts/\\d{4}/\\d{2}/[0-9a-f-]{36}\\.webp");
        verify(imageStorage).presignPut(eq(saved.getStagingKey()), eq("image/webp"), eq(482113L), any());
        assertThat(saved.getStagingKey()).matches("incoming/[0-9a-f-]{36}");
        assertThat(response.uploadId()).isEqualTo(UPLOAD_ID);
        assertThat(response.uploadUrl()).isEqualTo("https://r2.example/put");
        assertThat(response.headers()).isEqualTo(Map.of("Content-Type", "image/webp"));
        assertThat(response.expiresAt()).isEqualTo(LocalDateTime.of(2026, 12, 8, 14, 10, 0));
    }

    @Test
    void should_use_concert_poster_path_and_jpg_extension_when_admin_uploads_jpeg_poster() {
        // given
        UploadCreateRequest request = new UploadCreateRequest(UploadPurpose.CONCERT_POSTER, "image/jpeg", TEN_MB);
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(user(UserRole.ADMIN)));
        given(imageUploadRepository.countByUserIdAndCreatedAtAfter(eq(USER_ID), any())).willReturn(0L);
        given(imageUploadRepository.save(any(ImageUpload.class))).willAnswer(invocation -> withId(invocation.getArgument(0)));
        given(imageStorage.presignPut(anyString(), anyString(), anyLong(), any()))
                .willReturn(new PresignedUpload("https://r2.example/put", Instant.now()));

        // when
        imageUploadService.create(USER_ID, false, request);

        // then
        ArgumentCaptor<ImageUpload> captor = ArgumentCaptor.forClass(ImageUpload.class);
        verify(imageUploadRepository).save(captor.capture());
        assertThat(captor.getValue().getObjectKey()).matches("concerts/posters/\\d{4}/\\d{2}/[0-9a-f-]{36}\\.jpg");
    }

    @Test
    void should_throw_forbidden_when_user_requests_admin_only_purpose() {
        // given
        UploadCreateRequest request = new UploadCreateRequest(UploadPurpose.NOTICE, "image/png", 1000L);
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(user(UserRole.USER)));

        // when & then
        assertThatThrownBy(() -> imageUploadService.create(USER_ID, false, request))
                .isInstanceOf(BusinessException.class)
                .hasMessage(ErrorCode.FORBIDDEN.getMessage());
        verify(imageUploadRepository, never()).save(any());
    }

    @ParameterizedTest
    @EnumSource(value = UploadPurpose.class, names = {"PROFILE", "POST"})
    void should_throw_upload_not_open_when_member_photo_requested_before_open_time(UploadPurpose purpose) {
        // given
        UploadCreateRequest request = new UploadCreateRequest(purpose, "image/webp", 1000L);
        given(userUploadOpenPolicy.isOpen()).willReturn(false);

        // when & then
        assertThatThrownBy(() -> imageUploadService.create(USER_ID, false, request))
                .isInstanceOf(BusinessException.class)
                .hasMessage(ErrorCode.UPLOAD_NOT_OPEN.getMessage());
        verify(imageUploadRepository, never()).save(any());
    }

    @Test
    void should_issue_admin_upload_when_member_photo_not_open_yet() {
        // given
        UploadCreateRequest request = new UploadCreateRequest(UploadPurpose.NOTICE, "image/png", 1000L);
        lenient().when(userUploadOpenPolicy.isOpen()).thenReturn(false);
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(user(UserRole.ADMIN)));
        given(imageUploadRepository.countByUserIdAndCreatedAtAfter(eq(USER_ID), any())).willReturn(0L);
        given(imageUploadRepository.save(any(ImageUpload.class))).willAnswer(invocation -> withId(invocation.getArgument(0)));
        given(imageStorage.presignPut(anyString(), anyString(), anyLong(), any()))
                .willReturn(new PresignedUpload("https://r2.example/put", Instant.now()));

        // when
        UploadCreateResponse response = imageUploadService.create(USER_ID, false, request);

        // then
        assertThat(response.uploadId()).isEqualTo(UPLOAD_ID);
    }

    @Test
    void should_issue_concert_poster_upload_when_bot_requests_even_though_db_role_is_user() {
        // given
        UploadCreateRequest request = new UploadCreateRequest(UploadPurpose.CONCERT_POSTER, "image/webp", 1000L);
        given(imageUploadRepository.countByUserIdAndCreatedAtAfter(eq(USER_ID), any())).willReturn(0L);
        given(imageUploadRepository.save(any(ImageUpload.class))).willAnswer(invocation -> withId(invocation.getArgument(0)));
        given(imageStorage.presignPut(anyString(), anyString(), anyLong(), any()))
                .willReturn(new PresignedUpload("https://r2.example/put", Instant.now()));

        // when
        UploadCreateResponse response = imageUploadService.create(USER_ID, true, request);

        // then
        assertThat(response.uploadId()).isEqualTo(UPLOAD_ID);
        verify(userRepository, never()).findById(any());
    }

    @ParameterizedTest
    @EnumSource(value = UploadPurpose.class, names = {"NOTICE", "PROFILE", "POST"})
    void should_throw_forbidden_when_bot_requests_purpose_other_than_concert_poster_even_after_open_time(
            UploadPurpose purpose) {
        // given
        UploadCreateRequest request = new UploadCreateRequest(purpose, "image/webp", 1000L);
        lenient().when(userUploadOpenPolicy.isOpen()).thenReturn(true);

        // when & then
        assertThatThrownBy(() -> imageUploadService.create(USER_ID, true, request))
                .isInstanceOf(BusinessException.class)
                .hasMessage(ErrorCode.FORBIDDEN.getMessage());
        verify(imageUploadRepository, never()).save(any());
    }

    @ParameterizedTest
    @EnumSource(value = UploadPurpose.class, names = {"PROFILE", "POST"})
    void should_throw_forbidden_not_upload_not_open_when_bot_requests_member_photo_before_open_time(
            UploadPurpose purpose) {
        // given
        UploadCreateRequest request = new UploadCreateRequest(purpose, "image/webp", 1000L);
        lenient().when(userUploadOpenPolicy.isOpen()).thenReturn(false);

        // when & then
        assertThatThrownBy(() -> imageUploadService.create(USER_ID, true, request))
                .isInstanceOf(BusinessException.class)
                .hasMessage(ErrorCode.FORBIDDEN.getMessage());
    }

    @Test
    void should_throw_user_suspended_when_suspended_user_requests_upload() {
        // given
        UploadCreateRequest request = new UploadCreateRequest(UploadPurpose.POST, "image/png", 1000L);
        willThrow(new UserSuspendedException(null, null)).given(userStatusValidator).validateWritable(USER_ID);

        // when & then
        assertThatThrownBy(() -> imageUploadService.create(USER_ID, false, request))
                .isInstanceOf(UserSuspendedException.class);
        verify(imageUploadRepository, never()).save(any());
    }

    @Test
    void should_throw_content_type_not_allowed_when_gif_requested() {
        // given
        UploadCreateRequest request = new UploadCreateRequest(UploadPurpose.POST, "image/gif", 1000L);

        // when & then
        assertThatThrownBy(() -> imageUploadService.create(USER_ID, false, request))
                .isInstanceOf(BusinessException.class)
                .hasMessage(ErrorCode.UPLOAD_CONTENT_TYPE_NOT_ALLOWED.getMessage());
    }

    @Test
    void should_throw_size_exceeded_when_member_upload_exceeds_two_mb() {
        // given
        UploadCreateRequest request = new UploadCreateRequest(UploadPurpose.PROFILE, "image/webp", TWO_MB + 1);

        // when & then
        assertThatThrownBy(() -> imageUploadService.create(USER_ID, false, request))
                .isInstanceOf(BusinessException.class)
                .hasMessage(ErrorCode.UPLOAD_SIZE_EXCEEDED.getMessage());
    }

    @Test
    void should_throw_size_exceeded_when_admin_upload_exceeds_ten_mb() {
        // given
        UploadCreateRequest request = new UploadCreateRequest(UploadPurpose.NOTICE, "image/png", TEN_MB + 1);
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(user(UserRole.ADMIN)));

        // when & then
        assertThatThrownBy(() -> imageUploadService.create(USER_ID, false, request))
                .isInstanceOf(BusinessException.class)
                .hasMessage(ErrorCode.UPLOAD_SIZE_EXCEEDED.getMessage());
    }

    @Test
    void should_throw_limit_exceeded_when_user_issued_100_uploads_in_24_hours() {
        // given
        UploadCreateRequest request = new UploadCreateRequest(UploadPurpose.POST, "image/jpeg", 1000L);
        given(imageUploadRepository.countByUserIdAndCreatedAtAfter(eq(USER_ID), any())).willReturn(100L);

        // when & then
        assertThatThrownBy(() -> imageUploadService.create(USER_ID, false, request))
                .isInstanceOf(BusinessException.class)
                .hasMessage(ErrorCode.UPLOAD_LIMIT_EXCEEDED.getMessage());
        verify(imageUploadRepository, never()).save(any());
    }

    @Test
    void should_count_uploads_since_24_hours_ago_when_checking_limit() {
        // given
        UploadCreateRequest request = new UploadCreateRequest(UploadPurpose.POST, "image/jpeg", 1000L);
        given(imageUploadRepository.countByUserIdAndCreatedAtAfter(eq(USER_ID), any())).willReturn(100L);
        LocalDateTime before = LocalDateTime.now().minusHours(24);

        // when
        assertThatThrownBy(() -> imageUploadService.create(USER_ID, false, request));

        // then
        ArgumentCaptor<LocalDateTime> captor = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(imageUploadRepository).countByUserIdAndCreatedAtAfter(eq(USER_ID), captor.capture());
        assertThat(captor.getValue()).isBetween(before, LocalDateTime.now().minusHours(24));
    }

    // -------------------------------------------------------------------------
    // complete
    // -------------------------------------------------------------------------

    @Test
    void should_write_stripped_bytes_to_final_key_and_delete_staging_when_upload_valid() {
        // given
        givenPendingStagingContent(CONTENT);
        given(imageMetadataStripper.detect(CONTENT)).willReturn(Optional.of(ImageContentType.WEBP));
        given(imageMetadataStripper.strip(CONTENT, ImageContentType.WEBP)).willReturn(STRIPPED);
        given(imageUploadRepository.markCompleted(eq(UPLOAD_ID), eq((long) STRIPPED.length), any())).willReturn(1);
        given(imageStorage.publicUrl(OBJECT_KEY)).willReturn(PUBLIC_URL);

        // when
        UploadCompleteResponse response = imageUploadService.complete(USER_ID, UPLOAD_ID);

        // then
        InOrder inOrder = inOrder(imageStorage, imageUploadRepository);
        inOrder.verify(imageStorage).write(OBJECT_KEY, STRIPPED, "image/webp");
        inOrder.verify(imageUploadRepository).markCompleted(eq(UPLOAD_ID), eq((long) STRIPPED.length), any());
        inOrder.verify(imageStorage).delete(STAGING_KEY);
        assertThat(response).isEqualTo(new UploadCompleteResponse(UPLOAD_ID, PUBLIC_URL, "image/webp", STRIPPED.length));
    }

    @Test
    void should_read_staging_object_only_up_to_purpose_limit() {
        // given
        givenPendingStagingContent(CONTENT);
        given(imageMetadataStripper.detect(CONTENT)).willReturn(Optional.of(ImageContentType.WEBP));
        given(imageMetadataStripper.strip(CONTENT, ImageContentType.WEBP)).willReturn(CONTENT);
        given(imageUploadRepository.markCompleted(eq(UPLOAD_ID), anyLong(), any())).willReturn(1);

        // when
        imageUploadService.complete(USER_ID, UPLOAD_ID);

        // then
        verify(imageStorage).readUpTo(STAGING_KEY, TWO_MB);
    }

    @Test
    void should_return_success_when_staging_deletion_fails_after_completion() {
        // given
        givenPendingStagingContent(CONTENT);
        given(imageMetadataStripper.detect(CONTENT)).willReturn(Optional.of(ImageContentType.WEBP));
        given(imageMetadataStripper.strip(CONTENT, ImageContentType.WEBP)).willReturn(STRIPPED);
        given(imageUploadRepository.markCompleted(eq(UPLOAD_ID), anyLong(), any())).willReturn(1);
        willThrow(new RuntimeException("R2 unavailable")).given(imageStorage).delete(STAGING_KEY);
        given(imageStorage.publicUrl(OBJECT_KEY)).willReturn(PUBLIC_URL);

        // when
        UploadCompleteResponse response = imageUploadService.complete(USER_ID, UPLOAD_ID);

        // then
        assertThat(response.url()).isEqualTo(PUBLIC_URL);
    }

    @Test
    void should_return_same_response_without_storage_access_when_upload_already_completed() {
        // given
        given(imageUploadRepository.findById(UPLOAD_ID)).willReturn(Optional.of(upload(ImageUploadStatus.COMPLETED, 482113L)));
        given(imageStorage.publicUrl(OBJECT_KEY)).willReturn(PUBLIC_URL);

        // when
        UploadCompleteResponse response = imageUploadService.complete(USER_ID, UPLOAD_ID);

        // then
        assertThat(response).isEqualTo(new UploadCompleteResponse(UPLOAD_ID, PUBLIC_URL, "image/webp", 482113L));
        verify(imageStorage, never()).readUpTo(anyString(), anyLong());
        verify(imageUploadRepository, never()).markCompleted(anyLong(), anyLong(), any());
    }

    @Test
    void should_return_same_response_when_upload_already_attached() {
        // given
        given(imageUploadRepository.findById(UPLOAD_ID)).willReturn(Optional.of(upload(ImageUploadStatus.ATTACHED, 482113L)));
        given(imageStorage.publicUrl(OBJECT_KEY)).willReturn(PUBLIC_URL);

        // when
        UploadCompleteResponse response = imageUploadService.complete(USER_ID, UPLOAD_ID);

        // then
        assertThat(response.url()).isEqualTo(PUBLIC_URL);
        assertThat(response.size()).isEqualTo(482113L);
    }

    @Test
    void should_throw_not_found_when_upload_does_not_exist() {
        // given
        given(imageUploadRepository.findById(UPLOAD_ID)).willReturn(Optional.empty());

        // when & then
        assertThatThrownBy(() -> imageUploadService.complete(USER_ID, UPLOAD_ID))
                .isInstanceOf(BusinessException.class)
                .hasMessage(ErrorCode.UPLOAD_NOT_FOUND.getMessage());
    }

    @Test
    void should_throw_not_found_when_upload_belongs_to_other_user() {
        // given
        given(imageUploadRepository.findById(UPLOAD_ID)).willReturn(Optional.of(upload(ImageUploadStatus.PENDING, null)));

        // when & then
        assertThatThrownBy(() -> imageUploadService.complete(OTHER_USER_ID, UPLOAD_ID))
                .isInstanceOf(BusinessException.class)
                .hasMessage(ErrorCode.UPLOAD_NOT_FOUND.getMessage());
    }

    @Test
    void should_throw_not_found_when_upload_is_deleting() {
        // given
        given(imageUploadRepository.findById(UPLOAD_ID)).willReturn(Optional.of(upload(ImageUploadStatus.DELETING, null)));

        // when & then
        assertThatThrownBy(() -> imageUploadService.complete(USER_ID, UPLOAD_ID))
                .isInstanceOf(BusinessException.class)
                .hasMessage(ErrorCode.UPLOAD_NOT_FOUND.getMessage());
    }

    @Test
    void should_throw_object_missing_when_staging_object_not_in_storage() {
        // given
        given(imageUploadRepository.findById(UPLOAD_ID)).willReturn(Optional.of(upload(ImageUploadStatus.PENDING, null)));
        given(imageStorage.readUpTo(STAGING_KEY, TWO_MB)).willReturn(Optional.empty());

        // when & then
        assertThatThrownBy(() -> imageUploadService.complete(USER_ID, UPLOAD_ID))
                .isInstanceOf(BusinessException.class)
                .hasMessage(ErrorCode.UPLOAD_OBJECT_MISSING.getMessage());
        verify(imageStorage, never()).delete(anyString());
    }

    @Test
    void should_return_completed_response_when_concurrent_request_already_removed_staging_object() {
        // given
        given(imageUploadRepository.findById(UPLOAD_ID))
                .willReturn(Optional.of(upload(ImageUploadStatus.PENDING, null)))
                .willReturn(Optional.of(upload(ImageUploadStatus.COMPLETED, 482113L)));
        given(imageStorage.readUpTo(STAGING_KEY, TWO_MB)).willReturn(Optional.empty());
        given(imageStorage.publicUrl(OBJECT_KEY)).willReturn(PUBLIC_URL);

        // when
        UploadCompleteResponse response = imageUploadService.complete(USER_ID, UPLOAD_ID);

        // then
        assertThat(response).isEqualTo(new UploadCompleteResponse(UPLOAD_ID, PUBLIC_URL, "image/webp", 482113L));
        verify(imageStorage, never()).write(anyString(), any(), anyString());
    }

    @Test
    void should_delete_staging_and_throw_size_exceeded_when_staging_object_exceeds_limit() {
        // given
        givenPendingStagingContent(new byte[(int) TWO_MB + 1]);

        // when & then
        assertThatThrownBy(() -> imageUploadService.complete(USER_ID, UPLOAD_ID))
                .isInstanceOf(BusinessException.class)
                .hasMessage(ErrorCode.UPLOAD_SIZE_EXCEEDED.getMessage());
        verify(imageStorage).delete(STAGING_KEY);
        verify(imageStorage, never()).write(anyString(), any(), anyString());
    }

    @Test
    void should_delete_staging_and_throw_content_type_not_allowed_when_signature_differs() {
        // given
        givenPendingStagingContent(CONTENT);
        given(imageMetadataStripper.detect(CONTENT)).willReturn(Optional.of(ImageContentType.PNG));

        // when & then
        assertThatThrownBy(() -> imageUploadService.complete(USER_ID, UPLOAD_ID))
                .isInstanceOf(BusinessException.class)
                .hasMessage(ErrorCode.UPLOAD_CONTENT_TYPE_NOT_ALLOWED.getMessage());
        verify(imageStorage).delete(STAGING_KEY);
        verify(imageStorage, never()).write(anyString(), any(), anyString());
        verify(imageUploadRepository, never()).markCompleted(anyLong(), anyLong(), any());
    }

    @Test
    void should_delete_staging_and_throw_content_type_not_allowed_when_signature_unknown() {
        // given
        givenPendingStagingContent(CONTENT);
        given(imageMetadataStripper.detect(CONTENT)).willReturn(Optional.empty());

        // when & then
        assertThatThrownBy(() -> imageUploadService.complete(USER_ID, UPLOAD_ID))
                .isInstanceOf(BusinessException.class)
                .hasMessage(ErrorCode.UPLOAD_CONTENT_TYPE_NOT_ALLOWED.getMessage());
        verify(imageStorage).delete(STAGING_KEY);
    }

    @Test
    void should_delete_staging_and_throw_content_type_not_allowed_when_image_structure_malformed() {
        // given
        givenPendingStagingContent(CONTENT);
        given(imageMetadataStripper.detect(CONTENT)).willReturn(Optional.of(ImageContentType.WEBP));
        given(imageMetadataStripper.strip(CONTENT, ImageContentType.WEBP)).willThrow(new MalformedImageException());

        // when & then
        assertThatThrownBy(() -> imageUploadService.complete(USER_ID, UPLOAD_ID))
                .isInstanceOf(BusinessException.class)
                .hasMessage(ErrorCode.UPLOAD_CONTENT_TYPE_NOT_ALLOWED.getMessage());
        verify(imageStorage).delete(STAGING_KEY);
        verify(imageStorage, never()).write(anyString(), any(), anyString());
    }

    @Test
    void should_return_completed_response_when_concurrent_request_completed_first() {
        // given
        given(imageUploadRepository.findById(UPLOAD_ID))
                .willReturn(Optional.of(upload(ImageUploadStatus.PENDING, null)))
                .willReturn(Optional.of(upload(ImageUploadStatus.COMPLETED, (long) STRIPPED.length)));
        given(imageStorage.readUpTo(STAGING_KEY, TWO_MB)).willReturn(Optional.of(CONTENT));
        given(imageMetadataStripper.detect(CONTENT)).willReturn(Optional.of(ImageContentType.WEBP));
        given(imageMetadataStripper.strip(CONTENT, ImageContentType.WEBP)).willReturn(STRIPPED);
        given(imageUploadRepository.markCompleted(eq(UPLOAD_ID), anyLong(), any())).willReturn(0);
        given(imageStorage.publicUrl(OBJECT_KEY)).willReturn(PUBLIC_URL);

        // when
        UploadCompleteResponse response = imageUploadService.complete(USER_ID, UPLOAD_ID);

        // then
        assertThat(response).isEqualTo(new UploadCompleteResponse(UPLOAD_ID, PUBLIC_URL, "image/webp", STRIPPED.length));
        verify(imageStorage, never()).delete(OBJECT_KEY);
    }

    @Test
    void should_delete_written_final_object_and_throw_not_found_when_upload_became_deleting_during_completion() {
        // given
        given(imageUploadRepository.findById(UPLOAD_ID))
                .willReturn(Optional.of(upload(ImageUploadStatus.PENDING, null)))
                .willReturn(Optional.of(upload(ImageUploadStatus.DELETING, null)));
        given(imageStorage.readUpTo(STAGING_KEY, TWO_MB)).willReturn(Optional.of(CONTENT));
        given(imageMetadataStripper.detect(CONTENT)).willReturn(Optional.of(ImageContentType.WEBP));
        given(imageMetadataStripper.strip(CONTENT, ImageContentType.WEBP)).willReturn(CONTENT);
        given(imageUploadRepository.markCompleted(eq(UPLOAD_ID), anyLong(), any())).willReturn(0);

        // when & then
        assertThatThrownBy(() -> imageUploadService.complete(USER_ID, UPLOAD_ID))
                .isInstanceOf(BusinessException.class)
                .hasMessage(ErrorCode.UPLOAD_NOT_FOUND.getMessage());
        verify(imageStorage).delete(OBJECT_KEY);
    }

    @Test
    void should_delete_written_final_object_and_throw_not_found_when_record_purged_during_completion() {
        // given
        given(imageUploadRepository.findById(UPLOAD_ID))
                .willReturn(Optional.of(upload(ImageUploadStatus.PENDING, null)))
                .willReturn(Optional.empty());
        given(imageStorage.readUpTo(STAGING_KEY, TWO_MB)).willReturn(Optional.of(CONTENT));
        given(imageMetadataStripper.detect(CONTENT)).willReturn(Optional.of(ImageContentType.WEBP));
        given(imageMetadataStripper.strip(CONTENT, ImageContentType.WEBP)).willReturn(CONTENT);
        given(imageUploadRepository.markCompleted(eq(UPLOAD_ID), anyLong(), any())).willReturn(0);

        // when & then
        assertThatThrownBy(() -> imageUploadService.complete(USER_ID, UPLOAD_ID))
                .isInstanceOf(BusinessException.class)
                .hasMessage(ErrorCode.UPLOAD_NOT_FOUND.getMessage());
        verify(imageStorage).delete(OBJECT_KEY);
    }

    @Test
    void should_throw_storage_unavailable_without_writing_when_reading_staging_object_times_out() {
        // given
        given(imageUploadRepository.findById(UPLOAD_ID)).willReturn(Optional.of(upload(ImageUploadStatus.PENDING, null)));
        given(imageStorage.readUpTo(STAGING_KEY, TWO_MB))
                .willThrow(ApiCallTimeoutException.builder().message("timeout").build());

        // when & then
        assertThatThrownBy(() -> imageUploadService.complete(USER_ID, UPLOAD_ID))
                .isInstanceOf(BusinessException.class)
                .hasMessage(ErrorCode.UPLOAD_STORAGE_UNAVAILABLE.getMessage());
        verify(imageStorage, never()).write(anyString(), any(), anyString());
        verify(imageStorage, never()).delete(anyString());
        verify(imageUploadRepository, never()).markCompleted(anyLong(), anyLong(), any());
    }

    @Test
    void should_throw_storage_unavailable_and_keep_pending_when_writing_final_object_times_out() {
        // given
        givenPendingStagingContent(CONTENT);
        given(imageMetadataStripper.detect(CONTENT)).willReturn(Optional.of(ImageContentType.WEBP));
        given(imageMetadataStripper.strip(CONTENT, ImageContentType.WEBP)).willReturn(STRIPPED);
        willThrow(ApiCallAttemptTimeoutException.builder().message("timeout").build())
                .given(imageStorage).write(OBJECT_KEY, STRIPPED, "image/webp");

        // when & then
        assertThatThrownBy(() -> imageUploadService.complete(USER_ID, UPLOAD_ID))
                .isInstanceOf(BusinessException.class)
                .hasMessage(ErrorCode.UPLOAD_STORAGE_UNAVAILABLE.getMessage());
        verify(imageUploadRepository, never()).markCompleted(anyLong(), anyLong(), any());
        verify(imageStorage, never()).delete(anyString());
    }

    @Test
    void should_propagate_s3_exception_when_storage_returns_server_error() {
        // given
        given(imageUploadRepository.findById(UPLOAD_ID)).willReturn(Optional.of(upload(ImageUploadStatus.PENDING, null)));
        S3Exception serverError = (S3Exception) S3Exception.builder().statusCode(500).message("internal").build();
        given(imageStorage.readUpTo(STAGING_KEY, TWO_MB)).willThrow(serverError);

        // when & then
        assertThatThrownBy(() -> imageUploadService.complete(USER_ID, UPLOAD_ID))
                .isSameAs(serverError);
    }

    private void givenPendingStagingContent(byte[] content) {
        given(imageUploadRepository.findById(UPLOAD_ID)).willReturn(Optional.of(upload(ImageUploadStatus.PENDING, null)));
        given(imageStorage.readUpTo(STAGING_KEY, TWO_MB)).willReturn(Optional.of(content));
    }

    // -------------------------------------------------------------------------
    // fixtures
    // -------------------------------------------------------------------------

    private static ImageUpload upload(ImageUploadStatus status, Long sizeBytes) {
        return ImageUpload.builder()
                .id(UPLOAD_ID)
                .userId(USER_ID)
                .purpose(UploadPurpose.POST)
                .objectKey(OBJECT_KEY)
                .contentType("image/webp")
                .sizeBytes(sizeBytes)
                .status(status)
                .build();
    }

    private static ImageUpload withId(ImageUpload pending) {
        return ImageUpload.builder()
                .id(UPLOAD_ID)
                .userId(pending.getUserId())
                .purpose(pending.getPurpose())
                .objectKey(pending.getObjectKey())
                .contentType(pending.getContentType())
                .status(pending.getStatus())
                .build();
    }

    private static User user(UserRole role) {
        return User.builder()
                .id(USER_ID)
                .provider("google")
                .providerId("google-1")
                .role(role)
                .status(UserStatus.ACTIVE)
                .build();
    }
}
