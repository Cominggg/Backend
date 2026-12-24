package com.Coming.Backend.upload.service;

import com.Coming.Backend.auth.entity.User;
import com.Coming.Backend.auth.entity.UserRole;
import com.Coming.Backend.auth.repository.UserRepository;
import com.Coming.Backend.auth.service.UserStatusValidator;
import com.Coming.Backend.upload.dto.UploadCompleteResponse;
import com.Coming.Backend.upload.dto.UploadCreateRequest;
import com.Coming.Backend.upload.dto.UploadCreateResponse;
import com.Coming.Backend.upload.entity.ImageContentType;
import com.Coming.Backend.upload.entity.ImageUpload;
import com.Coming.Backend.upload.entity.ImageUploadStatus;
import com.Coming.Backend.upload.entity.UploadPurpose;
import com.Coming.Backend.upload.exception.UploadContentTypeNotAllowedException;
import com.Coming.Backend.upload.exception.UploadForbiddenException;
import com.Coming.Backend.upload.exception.UploadLimitExceededException;
import com.Coming.Backend.upload.exception.UploadNotFoundException;
import com.Coming.Backend.upload.exception.UploadNotOpenException;
import com.Coming.Backend.upload.exception.UploadObjectMissingException;
import com.Coming.Backend.upload.exception.UploadSizeExceededException;
import com.Coming.Backend.upload.exception.UploadStorageUnavailableException;
import com.Coming.Backend.upload.repository.ImageUploadRepository;
import com.Coming.Backend.upload.service.ImageMetadataStripper.MalformedImageException;
import com.Coming.Backend.upload.storage.ImageStorage;
import com.Coming.Backend.upload.storage.PresignedUpload;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import software.amazon.awssdk.core.exception.SdkClientException;

/**
 * presigned PUT URL 발급과 업로드 완료 확인 (uploads.md, image-policy.md).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ImageUploadService {

    static final Duration PRESIGNED_URL_TTL = Duration.ofMinutes(10);
    static final int ISSUE_LIMIT_PER_WINDOW = 100;
    static final Duration ISSUE_LIMIT_WINDOW = Duration.ofHours(24);

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final DateTimeFormatter KEY_MONTH_FORMAT = DateTimeFormatter.ofPattern("yyyy/MM");

    private final ImageUploadRepository imageUploadRepository;
    private final UserRepository userRepository;
    private final UserStatusValidator userStatusValidator;
    private final ImageStorage imageStorage;
    private final ImageMetadataStripper imageMetadataStripper;
    private final UserUploadOpenPolicy userUploadOpenPolicy;

    /**
     * 업로드 기록을 PENDING으로 만들고 스테이징 키에 대한 presigned PUT URL을 발급한다. 객체 키는 서버가 정하고,
     * URL에는 Content-Type과 size(정확한 바이트 수)를 Content-Length로 서명한다.
     *
     * @param isBot 수집 봇(ROLE_BOT) 인증 요청인지. 봇 계정의 DB 역할은 USER라 역할로 구분할 수 없다
     * @throws UploadForbiddenException             ADMIN 전용 purpose를 일반 회원이 요청했거나, 수집 봇이 CONCERT_POSTER 밖을 요청한 경우
     * @throws UploadNotOpenException               공개 시각 전에 회원 사진(PROFILE·POST)을 요청한 경우
     * @throws UploadContentTypeNotAllowedException contentType이 허용 형식이 아닌 경우
     * @throws UploadSizeExceededException          size가 purpose별 상한을 넘는 경우
     * @throws UploadLimitExceededException         최근 24시간 발급 건수가 한도에 이른 경우
     */
    @Transactional
    public UploadCreateResponse create(Long userId, boolean isBot, UploadCreateRequest request) {
        userStatusValidator.validateWritable(userId);
        UploadPurpose purpose = request.purpose();
        if (isBot ? purpose != UploadPurpose.CONCERT_POSTER : purpose.isAdminOnly() && !isAdmin(userId)) {
            throw new UploadForbiddenException();
        }
        if (!purpose.isAdminOnly() && !userUploadOpenPolicy.isOpen()) {
            throw new UploadNotOpenException();
        }
        ImageContentType contentType = ImageContentType.fromMimeType(request.contentType())
                .orElseThrow(UploadContentTypeNotAllowedException::new);
        if (purpose.exceedsMaxSize(request.size())) {
            throw new UploadSizeExceededException();
        }
        LocalDateTime now = LocalDateTime.now();
        if (imageUploadRepository.countByUserIdAndCreatedAtAfter(userId, now.minus(ISSUE_LIMIT_WINDOW))
                >= ISSUE_LIMIT_PER_WINDOW) {
            throw new UploadLimitExceededException();
        }

        String objectKey = objectKey(purpose, contentType, now);
        ImageUpload upload = imageUploadRepository.save(
                ImageUpload.pending(userId, purpose, objectKey, contentType.getMimeType()));
        PresignedUpload presigned = imageStorage.presignPut(
                upload.getStagingKey(), contentType.getMimeType(), request.size(), PRESIGNED_URL_TTL);
        return new UploadCreateResponse(
                upload.getId(),
                presigned.url(),
                Map.of("Content-Type", contentType.getMimeType()),
                LocalDateTime.ofInstant(presigned.expiresAt(), KST).truncatedTo(ChronoUnit.SECONDS));
    }

    /**
     * 스테이징 객체를 purpose별 상한까지만 읽어 형식을 확인하고, 메타데이터를 잘라 최종 키에 쓴 뒤 COMPLETED로 바꾸고
     * 스테이징 객체를 지운다. 이미 확인한 업로드는 같은 응답을 돌려준다(멱등). 크기·형식 위반이면 스테이징 객체를 지운다.
     * R2 입출력 동안 DB 트랜잭션을 잡지 않도록 상태 변경만 조건부 UPDATE로 한다.
     *
     * @throws UploadNotFoundException             없는 업로드, 다른 회원의 업로드, 삭제 중이거나 정리된 업로드
     * @throws UploadObjectMissingException        R2에 파일이 없는 경우
     * @throws UploadSizeExceededException         실제 파일이 purpose별 상한을 넘는 경우
     * @throws UploadContentTypeNotAllowedException 파일 시그니처가 선언한 형식과 다르거나 구조가 깨진 경우
     * @throws UploadStorageUnavailableException   R2 호출이 타임아웃·연결 실패로 끝난 경우. 상태는 그대로라 다시 호출할 수 있다
     */
    public UploadCompleteResponse complete(Long userId, Long uploadId) {
        try {
            return completeUpload(userId, uploadId);
        } catch (SdkClientException e) {
            log.warn("R2 호출 실패 — uploadId: {}, type: {}, error: {}", uploadId, e.getClass().getSimpleName(), e.getMessage());
            throw new UploadStorageUnavailableException();
        }
    }

    private UploadCompleteResponse completeUpload(Long userId, Long uploadId) {
        ImageUpload upload = findOwnedUpload(userId, uploadId);
        if (upload.isVerified()) {
            return UploadCompleteResponse.of(upload, imageStorage.publicUrl(upload.getObjectKey()));
        }
        ImageContentType contentType = ImageContentType.fromMimeType(upload.getContentType())
                .orElseThrow(UploadContentTypeNotAllowedException::new);
        Optional<byte[]> staged = imageStorage.readUpTo(upload.getStagingKey(), upload.getPurpose().getMaxSizeBytes());
        if (staged.isEmpty()) {
            // 동시에 들어온 완료 요청이 먼저 끝나 스테이징 객체를 지웠을 수 있다.
            return findCompletedResponse(userId, upload).orElseThrow(UploadObjectMissingException::new);
        }
        byte[] verified = verifyContent(upload, staged.get(), contentType);
        imageStorage.write(upload.getObjectKey(), verified, contentType.getMimeType());

        if (imageUploadRepository.markCompleted(uploadId, verified.length, LocalDateTime.now()) == 0) {
            return resolveConcurrentCompletion(userId, upload);
        }
        deleteStagingQuietly(upload);
        return new UploadCompleteResponse(uploadId, imageStorage.publicUrl(upload.getObjectKey()),
                contentType.getMimeType(), verified.length);
    }

    /**
     * 스테이징 객체의 크기·형식을 확인하고 메타데이터를 잘라낸 바이트를 돌려준다. 위반이면 스테이징 객체를 지운다.
     */
    private byte[] verifyContent(ImageUpload upload, byte[] content, ImageContentType contentType) {
        if (upload.getPurpose().exceedsMaxSize(content.length)) {
            imageStorage.delete(upload.getStagingKey());
            throw new UploadSizeExceededException();
        }
        return stripMetadata(upload.getStagingKey(), content, contentType);
    }

    /**
     * 조건부 UPDATE가 0건일 때: 동시에 들어온 완료 요청이 먼저 처리했으면 같은 응답을 돌려주고,
     * 그사이 정리 대상이 됐으면 방금 쓴 최종 객체가 기록 없이 남지 않도록 지운 뒤 404를 낸다.
     */
    private UploadCompleteResponse resolveConcurrentCompletion(Long userId, ImageUpload upload) {
        return findCompletedResponse(userId, upload).orElseGet(() -> {
            imageStorage.delete(upload.getObjectKey());
            throw new UploadNotFoundException();
        });
    }

    /** 기록을 다시 읽어 이미 확인을 마친(COMPLETED·ATTACHED) 업로드면 같은 응답을 만든다. */
    private Optional<UploadCompleteResponse> findCompletedResponse(Long userId, ImageUpload upload) {
        return imageUploadRepository.findById(upload.getId())
                .filter(found -> found.isOwnedBy(userId))
                .filter(ImageUpload::isVerified)
                .map(found -> UploadCompleteResponse.of(found, imageStorage.publicUrl(found.getObjectKey())));
    }

    /** 완료는 이미 커밋됐으므로 스테이징 삭제가 실패해도 응답은 성공으로 두고, 남은 객체는 정리 배치가 지운다. */
    private void deleteStagingQuietly(ImageUpload upload) {
        try {
            imageStorage.delete(upload.getStagingKey());
        } catch (RuntimeException e) {
            log.warn("스테이징 객체 삭제 실패 — uploadId: {}, error: {}", upload.getId(), e.getMessage());
        }
    }

    private byte[] stripMetadata(String stagingKey, byte[] content, ImageContentType declaredType) {
        boolean signatureMatches = imageMetadataStripper.detect(content)
                .filter(declaredType::equals)
                .isPresent();
        if (signatureMatches) {
            try {
                return imageMetadataStripper.strip(content, declaredType);
            } catch (MalformedImageException e) {
                // 구조가 깨져 메타데이터 제거를 보장할 수 없으면 선언한 형식의 파일로 보지 않는다.
            }
        }
        imageStorage.delete(stagingKey);
        throw new UploadContentTypeNotAllowedException();
    }

    private ImageUpload findOwnedUpload(Long userId, Long uploadId) {
        return imageUploadRepository.findById(uploadId)
                .filter(upload -> upload.isOwnedBy(userId))
                .filter(upload -> upload.getStatus() != ImageUploadStatus.DELETING)
                .orElseThrow(UploadNotFoundException::new);
    }

    /** validateWritable이 같은 트랜잭션에서 읽은 회원을 다시 쓰므로 추가 조회가 생기지 않는다. */
    private boolean isAdmin(Long userId) {
        return userRepository.findById(userId)
                .map(User::getRole)
                .filter(role -> role == UserRole.ADMIN)
                .isPresent();
    }

    private String objectKey(UploadPurpose purpose, ImageContentType contentType, LocalDateTime now) {
        return purpose.getPathPrefix() + "/" + now.format(KEY_MONTH_FORMAT) + "/"
                + UUID.randomUUID() + "." + contentType.getExtension();
    }
}
