package com.Coming.Backend.upload.storage;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Response;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.model.S3Object;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

/**
 * 이미지 버킷(R2) 접근과 공개 URL 변환을 맡는다.
 */
@Slf4j
@Component
public class ImageStorage {

    private static final int NOT_FOUND = 404;

    private final S3Client s3Client;
    private final S3Presigner s3Presigner;
    private final String bucket;
    private final String publicBaseUrl;

    public ImageStorage(S3Client s3Client, S3Presigner s3Presigner,
            @Value("${r2.bucket}") String bucket,
            @Value("${r2.public-base-url}") String publicBaseUrl) {
        this.s3Client = s3Client;
        this.s3Presigner = s3Presigner;
        this.bucket = bucket;
        this.publicBaseUrl = publicBaseUrl.endsWith("/")
                ? publicBaseUrl.substring(0, publicBaseUrl.length() - 1)
                : publicBaseUrl;
    }

    /**
     * Content-Type과 Content-Length를 서명에 넣은 PUT URL을 발급한다. 클라이언트가 다른 형식이나 다른 길이의 본문을
     * 올리면 R2가 서명 불일치(403)로 거부한다.
     */
    public PresignedUpload presignPut(String objectKey, String contentType, long contentLength, Duration ttl) {
        PutObjectRequest putRequest = PutObjectRequest.builder()
                .bucket(bucket)
                .key(objectKey)
                .contentType(contentType)
                .contentLength(contentLength)
                .build();
        PresignedPutObjectRequest presigned = s3Presigner.presignPutObject(PutObjectPresignRequest.builder()
                .signatureDuration(ttl)
                .putObjectRequest(putRequest)
                .build());
        return new PresignedUpload(presigned.url().toString(), presigned.expiration());
    }

    /**
     * 객체 앞부분을 최대 {@code maxBytes + 1}바이트까지 읽는다. 돌려받은 길이가 maxBytes보다 크면 상한을 넘는 객체다.
     * 범위 요청이라 객체가 아무리 커도 메모리에 상한 이상 올리지 않는다. 객체가 없으면 빈 값.
     */
    public Optional<byte[]> readUpTo(String objectKey, long maxBytes) {
        try {
            return Optional.of(s3Client.getObjectAsBytes(GetObjectRequest.builder()
                    .bucket(bucket)
                    .key(objectKey)
                    .range("bytes=0-" + maxBytes)
                    .build()).asByteArray());
        } catch (S3Exception e) {
            if (isNotFound(e)) {
                return Optional.empty();
            }
            throw e;
        }
    }

    public void write(String objectKey, byte[] content, String contentType) {
        s3Client.putObject(PutObjectRequest.builder()
                .bucket(bucket)
                .key(objectKey)
                .contentType(contentType)
                .build(), RequestBody.fromBytes(content));
    }

    /**
     * 객체를 지운다. 이미 없는 객체도 성공으로 본다 (정리 배치가 중복 실행돼도 안전).
     */
    public void delete(String objectKey) {
        try {
            s3Client.deleteObject(DeleteObjectRequest.builder()
                    .bucket(bucket)
                    .key(objectKey)
                    .build());
        } catch (S3Exception e) {
            if (!isNotFound(e)) {
                throw e;
            }
        }
    }

    /**
     * prefix 아래에서 마지막 수정이 olderThan 이전인 객체를 최대 limit건 지운다. 한 건이 실패해도 로그만 남기고
     * 나머지를 계속 지운다(실패분은 다음 회차에 다시 시도).
     *
     * @return 지운 건수
     */
    public int deleteObjectsOlderThan(String prefix, Instant olderThan, int limit) {
        int deleted = 0;
        String continuationToken = null;
        do {
            ListObjectsV2Response page = s3Client.listObjectsV2(ListObjectsV2Request.builder()
                    .bucket(bucket)
                    .prefix(prefix)
                    .continuationToken(continuationToken)
                    .build());
            for (S3Object object : page.contents()) {
                if (deleted >= limit) {
                    return deleted;
                }
                if (object.lastModified().isBefore(olderThan) && deleteQuietly(object.key())) {
                    deleted++;
                }
            }
            continuationToken = page.nextContinuationToken();
        } while (continuationToken != null);
        return deleted;
    }

    private boolean deleteQuietly(String objectKey) {
        try {
            delete(objectKey);
            return true;
        } catch (RuntimeException e) {
            log.warn("스테이징 객체 삭제 실패 — key: {}, error: {}", objectKey, e.getMessage());
            return false;
        }
    }

    public String publicUrl(String objectKey) {
        return publicBaseUrl + "/" + objectKey;
    }

    /**
     * 공개 URL에서 객체 키를 꺼낸다. 이 버킷의 공개 도메인 URL이 아니거나 쿼리·프래그먼트가 붙어 있으면 빈 값.
     * 서버가 만드는 객체 키에는 '?'·'#'이 없으므로, 붙은 URL은 저장된 URL과 다른 값으로 보고 거부한다.
     */
    public Optional<String> objectKeyOf(String url) {
        String prefix = publicBaseUrl + "/";
        if (url == null || !url.startsWith(prefix) || url.length() == prefix.length()
                || url.indexOf('?') >= 0 || url.indexOf('#') >= 0) {
            return Optional.empty();
        }
        return Optional.of(url.substring(prefix.length()));
    }

    private boolean isNotFound(S3Exception e) {
        return e instanceof NoSuchKeyException || e.statusCode() == NOT_FOUND;
    }
}
