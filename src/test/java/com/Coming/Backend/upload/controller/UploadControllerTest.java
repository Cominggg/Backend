package com.Coming.Backend.upload.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.Coming.Backend.auth.exception.UserSuspendedException;
import com.Coming.Backend.common.discord.NoOpDiscordNotifier;
import com.Coming.Backend.common.exception.ErrorCode;
import com.Coming.Backend.common.exception.GlobalExceptionHandler;
import com.Coming.Backend.upload.dto.UploadCompleteResponse;
import com.Coming.Backend.upload.dto.UploadCreateRequest;
import com.Coming.Backend.upload.dto.UploadCreateResponse;
import com.Coming.Backend.upload.entity.UploadPurpose;
import com.Coming.Backend.upload.exception.UploadContentTypeNotAllowedException;
import com.Coming.Backend.upload.exception.UploadForbiddenException;
import com.Coming.Backend.upload.exception.UploadLimitExceededException;
import com.Coming.Backend.upload.exception.UploadNotFoundException;
import com.Coming.Backend.upload.exception.UploadObjectMissingException;
import com.Coming.Backend.upload.exception.UploadSizeExceededException;
import com.Coming.Backend.upload.exception.UploadStorageUnavailableException;
import com.Coming.Backend.upload.service.ImageUploadService;
import java.time.LocalDateTime;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class UploadControllerTest {

    private static final Long UPLOAD_ID = 1024L;

    private MockMvc mockMvc;

    @Mock
    private ImageUploadService imageUploadService;

    @InjectMocks
    private UploadController uploadController;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(uploadController)
                .setControllerAdvice(new GlobalExceptionHandler(new NoOpDiscordNotifier()))
                .build();
    }

    // -------------------------------------------------------------------------
    // POST /api/uploads
    // -------------------------------------------------------------------------

    @Test
    void should_return_201_with_upload_url_when_upload_created() throws Exception {
        // given
        given(imageUploadService.create(isNull(), eq(false), eq(new UploadCreateRequest(UploadPurpose.POST, "image/webp", 482113L))))
                .willReturn(new UploadCreateResponse(UPLOAD_ID, "https://r2.example/put?X-Amz-Signature=abc",
                        Map.of("Content-Type", "image/webp"), LocalDateTime.of(2026, 12, 8, 14, 10, 0)));

        // when & then
        createUpload("{\"purpose\":\"POST\",\"contentType\":\"image/webp\",\"size\":482113}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.uploadId").value(UPLOAD_ID))
                .andExpect(jsonPath("$.uploadUrl").value("https://r2.example/put?X-Amz-Signature=abc"))
                .andExpect(jsonPath("$.headers['Content-Type']").value("image/webp"))
                .andExpect(jsonPath("$.expiresAt").value("2026-12-08T14:10:00"));
    }

    @Test
    void should_return_400_invalid_input_when_purpose_not_allowed_value() throws Exception {
        // when & then
        createUpload("{\"purpose\":\"BANNER\",\"contentType\":\"image/webp\",\"size\":1000}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ErrorCode.INVALID_INPUT.name()));
        verifyNoInteractions(imageUploadService);
    }

    @Test
    void should_return_400_invalid_input_when_content_type_missing() throws Exception {
        // when & then
        createUpload("{\"purpose\":\"POST\",\"size\":1000}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ErrorCode.INVALID_INPUT.name()));
        verifyNoInteractions(imageUploadService);
    }

    @Test
    void should_return_400_invalid_input_when_size_less_than_1() throws Exception {
        // when & then
        createUpload("{\"purpose\":\"POST\",\"contentType\":\"image/webp\",\"size\":0}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ErrorCode.INVALID_INPUT.name()));
        verifyNoInteractions(imageUploadService);
    }

    @Test
    void should_return_400_when_content_type_not_allowed() throws Exception {
        // given
        given(imageUploadService.create(isNull(), eq(false), any())).willThrow(new UploadContentTypeNotAllowedException());

        // when & then
        createUpload("{\"purpose\":\"POST\",\"contentType\":\"image/gif\",\"size\":1000}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ErrorCode.UPLOAD_CONTENT_TYPE_NOT_ALLOWED.name()))
                .andExpect(jsonPath("$.message").exists());
    }

    @Test
    void should_return_400_when_size_exceeded() throws Exception {
        // given
        given(imageUploadService.create(isNull(), eq(false), any())).willThrow(new UploadSizeExceededException());

        // when & then
        createUpload("{\"purpose\":\"POST\",\"contentType\":\"image/webp\",\"size\":3000000}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ErrorCode.UPLOAD_SIZE_EXCEEDED.name()));
    }

    @Test
    void should_return_403_forbidden_when_user_requests_admin_only_purpose() throws Exception {
        // given
        given(imageUploadService.create(isNull(), eq(false), any())).willThrow(new UploadForbiddenException());

        // when & then
        createUpload("{\"purpose\":\"NOTICE\",\"contentType\":\"image/webp\",\"size\":1000}")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(ErrorCode.FORBIDDEN.name()));
    }

    @Test
    void should_return_403_user_suspended_when_suspended_user_requests_upload() throws Exception {
        // given
        given(imageUploadService.create(isNull(), eq(false), any())).willThrow(new UserSuspendedException(null, null));

        // when & then
        createUpload("{\"purpose\":\"POST\",\"contentType\":\"image/webp\",\"size\":1000}")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(ErrorCode.USER_SUSPENDED.name()));
    }

    @Test
    void should_return_429_when_upload_limit_exceeded() throws Exception {
        // given
        given(imageUploadService.create(isNull(), eq(false), any())).willThrow(new UploadLimitExceededException());

        // when & then
        createUpload("{\"purpose\":\"POST\",\"contentType\":\"image/webp\",\"size\":1000}")
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value(ErrorCode.UPLOAD_LIMIT_EXCEEDED.name()));
    }

    // -------------------------------------------------------------------------
    // POST /api/uploads/{uploadId}/complete
    // -------------------------------------------------------------------------

    @Test
    void should_return_200_with_public_url_when_upload_completed() throws Exception {
        // given
        given(imageUploadService.complete(isNull(), eq(UPLOAD_ID))).willReturn(new UploadCompleteResponse(
                UPLOAD_ID, "https://img.comingg.com/posts/2026/12/3f2a.webp", "image/webp", 482113L));

        // when & then
        mockMvc.perform(post("/api/uploads/{uploadId}/complete", UPLOAD_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.uploadId").value(UPLOAD_ID))
                .andExpect(jsonPath("$.url").value("https://img.comingg.com/posts/2026/12/3f2a.webp"))
                .andExpect(jsonPath("$.contentType").value("image/webp"))
                .andExpect(jsonPath("$.size").value(482113));
    }

    @Test
    void should_return_404_when_upload_not_found() throws Exception {
        // given
        given(imageUploadService.complete(isNull(), eq(UPLOAD_ID))).willThrow(new UploadNotFoundException());

        // when & then
        mockMvc.perform(post("/api/uploads/{uploadId}/complete", UPLOAD_ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(ErrorCode.UPLOAD_NOT_FOUND.name()));
    }

    @Test
    void should_return_400_when_upload_object_missing() throws Exception {
        // given
        given(imageUploadService.complete(isNull(), eq(UPLOAD_ID))).willThrow(new UploadObjectMissingException());

        // when & then
        mockMvc.perform(post("/api/uploads/{uploadId}/complete", UPLOAD_ID))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ErrorCode.UPLOAD_OBJECT_MISSING.name()));
    }

    @Test
    void should_return_503_when_upload_storage_unavailable() throws Exception {
        // given
        given(imageUploadService.complete(isNull(), eq(UPLOAD_ID))).willThrow(new UploadStorageUnavailableException());

        // when & then
        mockMvc.perform(post("/api/uploads/{uploadId}/complete", UPLOAD_ID))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value(ErrorCode.UPLOAD_STORAGE_UNAVAILABLE.name()));
    }

    @Test
    void should_return_400_invalid_input_when_upload_id_not_number() throws Exception {
        // when & then
        mockMvc.perform(post("/api/uploads/abc/complete"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ErrorCode.INVALID_INPUT.name()));
    }

    private ResultActions createUpload(String body) throws Exception {
        return mockMvc.perform(post("/api/uploads")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }
}
