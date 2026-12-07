package com.Coming.Backend.upload.dto;

import com.Coming.Backend.upload.entity.ImageUpload;

public record UploadCompleteResponse(
        Long uploadId,
        String url,
        String contentType,
        long size
) {

    public static UploadCompleteResponse of(ImageUpload upload, String url) {
        return new UploadCompleteResponse(upload.getId(), url, upload.getContentType(), upload.getSizeBytes());
    }
}
