package com.Coming.Backend.upload.storage;

import java.time.Instant;

/**
 * presigned PUT URL과 만료 시각.
 */
public record PresignedUpload(String url, Instant expiresAt) {
}
