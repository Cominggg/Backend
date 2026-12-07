package com.Coming.Backend.upload.entity;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ImageUploadTest {

    @Test
    void should_derive_staging_key_from_final_key_uuid() {
        // given
        ImageUpload upload = ImageUpload.pending(1L, UploadPurpose.CONCERT_POSTER,
                "concerts/posters/2026/12/3f2a9c1e-0000-4000-8000-000000000001.jpg", "image/jpeg");

        // when & then
        assertThat(upload.getStagingKey()).isEqualTo("incoming/3f2a9c1e-0000-4000-8000-000000000001");
    }
}
