package com.Coming.Backend.upload.dto;

import com.Coming.Backend.upload.entity.UploadPurpose;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record UploadCreateRequest(
        @NotNull
        UploadPurpose purpose,

        @NotBlank
        String contentType,

        @NotNull
        @Min(1)
        Long size
) {
}
