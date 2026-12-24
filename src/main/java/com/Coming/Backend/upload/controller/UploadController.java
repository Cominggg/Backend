package com.Coming.Backend.upload.controller;

import com.Coming.Backend.auth.bot.BotApiKeyAuthenticationFilter;
import com.Coming.Backend.upload.dto.UploadCompleteResponse;
import com.Coming.Backend.upload.dto.UploadCreateRequest;
import com.Coming.Backend.upload.dto.UploadCreateResponse;
import com.Coming.Backend.upload.service.ImageUploadService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Upload")
@RestController
@RequestMapping("/api/uploads")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class UploadController {

    private final ImageUploadService imageUploadService;

    @Operation(summary = "이미지 업로드 시작 (presigned PUT URL 발급)")
    @ApiResponse(responseCode = "400", description = "INVALID_INPUT · UPLOAD_CONTENT_TYPE_NOT_ALLOWED · UPLOAD_SIZE_EXCEEDED")
    @ApiResponse(responseCode = "403", description = "FORBIDDEN — ADMIN 전용 purpose, 수집 봇의 CONCERT_POSTER 밖 purpose · UPLOAD_NOT_OPEN — 공개 시각 전 PROFILE·POST · USER_SUSPENDED")
    @ApiResponse(responseCode = "429", description = "UPLOAD_LIMIT_EXCEEDED — 최근 24시간 100건 초과")
    @PostMapping
    public ResponseEntity<UploadCreateResponse> createUpload(
            @AuthenticationPrincipal Long userId,
            Authentication authentication,
            @Valid @RequestBody UploadCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(imageUploadService.create(
                userId, BotApiKeyAuthenticationFilter.isBot(authentication), request));
    }

    @Operation(summary = "이미지 업로드 완료 확인")
    @ApiResponse(responseCode = "400", description = "UPLOAD_OBJECT_MISSING · UPLOAD_SIZE_EXCEEDED · UPLOAD_CONTENT_TYPE_NOT_ALLOWED")
    @ApiResponse(responseCode = "404", description = "UPLOAD_NOT_FOUND")
    @ApiResponse(responseCode = "503", description = "UPLOAD_STORAGE_UNAVAILABLE — R2 타임아웃·연결 실패, 같은 uploadId로 다시 호출")
    @PostMapping("/{uploadId}/complete")
    public ResponseEntity<UploadCompleteResponse> completeUpload(
            @AuthenticationPrincipal Long userId,
            @PathVariable Long uploadId) {
        return ResponseEntity.ok(imageUploadService.complete(userId, uploadId));
    }
}
