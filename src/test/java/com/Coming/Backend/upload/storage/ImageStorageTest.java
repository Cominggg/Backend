package com.Coming.Backend.upload.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectResponse;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Response;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.model.S3Object;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

class ImageStorageTest {

    private static final String BUCKET = "coming-images-dev";
    private static final String OBJECT_KEY = "posts/2026/12/3f2a.webp";
    private static final String STAGING_KEY = "incoming/3f2a";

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

    private static S3Object object(String key, Instant lastModified) {
        return S3Object.builder().key(key).lastModified(lastModified).build();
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
        PresignedUpload presigned = imageStorage.presignPut(STAGING_KEY, "image/webp", 482113L, Duration.ofMinutes(10));

        // then
        assertThat(presigned.url())
                .startsWith("https://account.r2.cloudflarestorage.com/" + BUCKET + "/" + STAGING_KEY + "?")
                .contains("X-Amz-Signature=")
                .contains("X-Amz-Expires=600")
                .contains("X-Amz-SignedHeaders=content-length%3Bcontent-type%3Bhost");
        assertThat(presigned.expiresAt()).isBetween(before.plusSeconds(599), Instant.now().plusSeconds(601));
    }

    @Test
    void should_request_range_up_to_max_plus_one_byte_when_reading() {
        // given
        given(s3Client.getObjectAsBytes(any(GetObjectRequest.class)))
                .willReturn(ResponseBytes.fromByteArray(GetObjectResponse.builder().build(), new byte[]{1, 2}));

        // when
        Optional<byte[]> content = imageStorage.readUpTo(STAGING_KEY, 2048);

        // then
        ArgumentCaptor<GetObjectRequest> captor = ArgumentCaptor.forClass(GetObjectRequest.class);
        verify(s3Client).getObjectAsBytes(captor.capture());
        assertThat(captor.getValue().range()).isEqualTo("bytes=0-2048");
        assertThat(captor.getValue().key()).isEqualTo(STAGING_KEY);
        assertThat(content).hasValueSatisfying(bytes -> assertThat(bytes).containsExactly(1, 2));
    }

    @Test
    void should_return_empty_when_reading_missing_object() {
        // given
        given(s3Client.getObjectAsBytes(any(GetObjectRequest.class)))
                .willThrow(NoSuchKeyException.builder().statusCode(404).build());

        // when & then
        assertThat(imageStorage.readUpTo(STAGING_KEY, 2048)).isEmpty();
    }

    @Test
    void should_rethrow_when_reading_fails_with_other_status() {
        // given
        given(s3Client.getObjectAsBytes(any(GetObjectRequest.class)))
                .willThrow(S3Exception.builder().statusCode(500).build());

        // when & then
        assertThatThrownBy(() -> imageStorage.readUpTo(STAGING_KEY, 2048)).isInstanceOf(S3Exception.class);
    }

    @Test
    void should_delete_only_objects_older_than_cutoff_across_pages_when_sweeping_prefix() {
        // given
        Instant cutoff = Instant.parse("2026-12-07T00:00:00Z");
        given(s3Client.listObjectsV2(any(ListObjectsV2Request.class)))
                .willReturn(ListObjectsV2Response.builder()
                        .contents(object("incoming/old-1", cutoff.minusSeconds(1)), object("incoming/new", cutoff.plusSeconds(1)))
                        .nextContinuationToken("next")
                        .build())
                .willReturn(ListObjectsV2Response.builder()
                        .contents(object("incoming/old-2", cutoff.minusSeconds(60)))
                        .build());

        // when
        int deleted = imageStorage.deleteObjectsOlderThan("incoming/", cutoff, 500);

        // then
        assertThat(deleted).isEqualTo(2);
        ArgumentCaptor<DeleteObjectRequest> captor = ArgumentCaptor.forClass(DeleteObjectRequest.class);
        verify(s3Client, times(2)).deleteObject(captor.capture());
        assertThat(captor.getAllValues()).extracting(DeleteObjectRequest::key)
                .containsExactly("incoming/old-1", "incoming/old-2");
    }

    @Test
    void should_continue_sweeping_when_one_object_deletion_fails() {
        // given
        Instant cutoff = Instant.parse("2026-12-07T00:00:00Z");
        given(s3Client.listObjectsV2(any(ListObjectsV2Request.class)))
                .willReturn(ListObjectsV2Response.builder()
                        .contents(object("incoming/fail", cutoff.minusSeconds(1)), object("incoming/ok", cutoff.minusSeconds(1)))
                        .build());
        given(s3Client.deleteObject(any(DeleteObjectRequest.class)))
                .willThrow(S3Exception.builder().statusCode(503).build())
                .willReturn(DeleteObjectResponse.builder().build());

        // when
        int deleted = imageStorage.deleteObjectsOlderThan("incoming/", cutoff, 500);

        // then
        assertThat(deleted).isEqualTo(1);
        verify(s3Client, times(2)).deleteObject(any(DeleteObjectRequest.class));
    }

    @Test
    void should_stop_at_limit_when_sweeping_prefix() {
        // given
        Instant cutoff = Instant.parse("2026-12-07T00:00:00Z");
        given(s3Client.listObjectsV2(any(ListObjectsV2Request.class)))
                .willReturn(ListObjectsV2Response.builder()
                        .contents(object("incoming/a", cutoff.minusSeconds(1)), object("incoming/b", cutoff.minusSeconds(1)))
                        .build());

        // when
        int deleted = imageStorage.deleteObjectsOlderThan("incoming/", cutoff, 1);

        // then
        assertThat(deleted).isEqualTo(1);
        verify(s3Client, times(1)).deleteObject(any(DeleteObjectRequest.class));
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

    @Test
    void should_return_empty_when_public_image_url_has_query_or_fragment() {
        // when & then
        assertThat(imageStorage.objectKeyOf("https://img.comingg.com/" + OBJECT_KEY + "?v=1")).isEmpty();
        assertThat(imageStorage.objectKeyOf("https://img.comingg.com/" + OBJECT_KEY + "#top")).isEmpty();
        assertThat(imageStorage.objectKeyOf("https://img.comingg.com/" + OBJECT_KEY + "?")).isEmpty();
    }
}
