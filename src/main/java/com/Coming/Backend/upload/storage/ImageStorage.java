package com.Coming.Backend.upload.storage;

import java.time.Duration;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

/**
 * 이미지 버킷(R2) 접근과 공개 URL 변환을 맡는다.
 */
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
     * Content-Type을 서명에 넣은 PUT URL을 발급한다. 클라이언트가 다른 Content-Type으로 올리면 R2가 403으로 거부한다.
     */
    public PresignedUpload presignPut(String objectKey, String contentType, Duration ttl) {
        PutObjectRequest putRequest = PutObjectRequest.builder()
                .bucket(bucket)
                .key(objectKey)
                .contentType(contentType)
                .build();
        PresignedPutObjectRequest presigned = s3Presigner.presignPutObject(PutObjectPresignRequest.builder()
                .signatureDuration(ttl)
                .putObjectRequest(putRequest)
                .build());
        return new PresignedUpload(presigned.url().toString(), presigned.expiration());
    }

    /**
     * 객체 크기(바이트). 객체가 없으면 빈 값.
     */
    public Optional<Long> findSize(String objectKey) {
        try {
            return Optional.of(s3Client.headObject(HeadObjectRequest.builder()
                    .bucket(bucket)
                    .key(objectKey)
                    .build()).contentLength());
        } catch (S3Exception e) {
            if (isNotFound(e)) {
                return Optional.empty();
            }
            throw e;
        }
    }

    public byte[] read(String objectKey) {
        return s3Client.getObjectAsBytes(GetObjectRequest.builder()
                .bucket(bucket)
                .key(objectKey)
                .build()).asByteArray();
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

    public String publicUrl(String objectKey) {
        return publicBaseUrl + "/" + objectKey;
    }

    /**
     * 공개 URL에서 객체 키를 꺼낸다. 이 버킷의 공개 도메인 URL이 아니면 빈 값.
     */
    public Optional<String> objectKeyOf(String url) {
        String prefix = publicBaseUrl + "/";
        if (url == null || !url.startsWith(prefix) || url.length() == prefix.length()) {
            return Optional.empty();
        }
        return Optional.of(url.substring(prefix.length()));
    }

    private boolean isNotFound(S3Exception e) {
        return e instanceof NoSuchKeyException || e.statusCode() == NOT_FOUND;
    }
}
