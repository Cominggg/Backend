package com.Coming.Backend.upload.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

class ImageStorageTest {

    private static final String BUCKET = "coming-images-dev";
    private static final String OBJECT_KEY = "posts/2026/12/3f2a.webp";

    private S3Client s3Client;
    private S3Presigner s3Presigner;
    private ImageStorage imageStorage;

    @BeforeEach
    void setUp() {
        s3Client = mock(S3Client.class);
        // presign은 네트워크 없이 서명만 계산하므로 실제 presigner를 쓴다.
        s3Presigner = S3Presigner.builder()
                .endpointOverride(URI.create("https://account.r2.cloudflarestorage.com"))
                .region(Region.of("auto"))
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("key", "secret")))
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build())
                .build();
        imageStorage = new ImageStorage(s3Client, s3Presigner, BUCKET, "https://img.comingg.com/");
    }

    @AfterEach
    void tearDown() {
        s3Presigner.close();
    }

    @Test
    void should_return_presigned_put_url_signed_with_content_type_when_presigning() {
        // given
        Instant before = Instant.now();

        // when
        PresignedUpload presigned = imageStorage.presignPut(OBJECT_KEY, "image/webp", Duration.ofMinutes(10));

        // then
        assertThat(presigned.url())
                .startsWith("https://account.r2.cloudflarestorage.com/" + BUCKET + "/" + OBJECT_KEY + "?")
                .contains("X-Amz-Signature=")
                .contains("X-Amz-Expires=600")
                .contains("content-type");
        assertThat(presigned.expiresAt()).isBetween(before.plusSeconds(599), Instant.now().plusSeconds(601));
    }

    @Test
    void should_return_size_when_object_exists() {
        // given
        given(s3Client.headObject(any(HeadObjectRequest.class)))
                .willReturn(HeadObjectResponse.builder().contentLength(482113L).build());

        // when & then
        assertThat(imageStorage.findSize(OBJECT_KEY)).contains(482113L);
    }

    @Test
    void should_return_empty_when_head_object_returns_404() {
        // given
        given(s3Client.headObject(any(HeadObjectRequest.class)))
                .willThrow(S3Exception.builder().statusCode(404).build());

        // when & then
        assertThat(imageStorage.findSize(OBJECT_KEY)).isEmpty();
    }

    @Test
    void should_rethrow_when_head_object_fails_with_other_status() {
        // given
        given(s3Client.headObject(any(HeadObjectRequest.class)))
                .willThrow(S3Exception.builder().statusCode(500).build());

        // when & then
        assertThatThrownBy(() -> imageStorage.findSize(OBJECT_KEY)).isInstanceOf(S3Exception.class);
    }

    @Test
    void should_treat_delete_as_success_when_object_already_missing() {
        // given
        given(s3Client.deleteObject(any(DeleteObjectRequest.class)))
                .willThrow(NoSuchKeyException.builder().statusCode(404).build());

        // when & then
        assertThatCode(() -> imageStorage.delete(OBJECT_KEY)).doesNotThrowAnyException();
    }

    @Test
    void should_rethrow_when_delete_fails_with_other_status() {
        // given
        given(s3Client.deleteObject(any(DeleteObjectRequest.class)))
                .willThrow(S3Exception.builder().statusCode(503).build());

        // when & then
        assertThatThrownBy(() -> imageStorage.delete(OBJECT_KEY)).isInstanceOf(S3Exception.class);
    }

    @Test
    void should_build_public_url_without_double_slash_when_base_url_has_trailing_slash() {
        // when & then
        assertThat(imageStorage.publicUrl(OBJECT_KEY)).isEqualTo("https://img.comingg.com/" + OBJECT_KEY);
    }

    @Test
    void should_extract_object_key_when_public_image_url_given() {
        // when & then
        assertThat(imageStorage.objectKeyOf("https://img.comingg.com/" + OBJECT_KEY)).contains(OBJECT_KEY);
    }

    @Test
    void should_return_empty_when_url_is_not_public_image_url() {
        // when & then
        assertThat(imageStorage.objectKeyOf("https://img.comingg.com.evil.com/" + OBJECT_KEY)).isEmpty();
        assertThat(imageStorage.objectKeyOf("http://www.kopis.or.kr/poster.jpg")).isEmpty();
        assertThat(imageStorage.objectKeyOf("https://img.comingg.com/")).isEmpty();
        assertThat(imageStorage.objectKeyOf(null)).isEmpty();
    }
}
