package com.Coming.Backend.upload.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.LocalDateTime;
import java.util.Map;

public record UploadCreateResponse(
        Long uploadId,
        String uploadUrl,
        Map<String, String> headers,
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
        LocalDateTime expiresAt
) {
}
