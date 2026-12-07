package com.Coming.Backend.upload.entity;

import lombok.Getter;

/**
 * 업로드 용도. 객체 키 경로, 서버 크기 상한, 관리자 전용 여부를 정한다 (image-policy.md "제한값").
 */
@Getter
public enum UploadPurpose {

    PROFILE("profiles", 2L * 1024 * 1024, false),
    POST("posts", 2L * 1024 * 1024, false),
    NOTICE("notices", 10L * 1024 * 1024, true),
    CONCERT_POSTER("concerts/posters", 10L * 1024 * 1024, true);

    private final String pathPrefix;
    private final long maxSizeBytes;
    private final boolean adminOnly;

    UploadPurpose(String pathPrefix, long maxSizeBytes, boolean adminOnly) {
        this.pathPrefix = pathPrefix;
        this.maxSizeBytes = maxSizeBytes;
        this.adminOnly = adminOnly;
    }

    public boolean exceedsMaxSize(long sizeBytes) {
        return sizeBytes > maxSizeBytes;
    }
}
