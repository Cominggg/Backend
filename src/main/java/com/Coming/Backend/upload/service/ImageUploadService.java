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
import com.Coming.Backend.upload.exception.UploadObjectMissingException;
import com.Coming.Backend.upload.exception.UploadSizeExceededException;
import com.Coming.Backend.upload.repository.ImageUploadRepository;
import com.Coming.Backend.upload.service.ImageMetadataStripper.MalformedImageException;
import com.Coming.Backend.upload.storage.ImageStorage;
import com.Coming.Backend.upload.storage.PresignedUpload;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * presigned PUT URL 발급과 업로드 완료 확인 (uploads.md, image-policy.md).
 */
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

    /**
     * 업로드 기록을 PENDING으로 만들고 presigned PUT URL을 발급한다. 객체 키는 서버가 정한다.
     *
     * @throws UploadForbiddenException             ADMIN 전용 purpose를 일반 회원이 요청한 경우
     * @throws UploadContentTypeNotAllowedException contentType이 허용 형식이 아닌 경우
     * @throws UploadSizeExceededException          size가 purpose별 상한을 넘는 경우
     * @throws UploadLimitExceededException         최근 24시간 발급 건수가 한도에 이른 경우
     */
    @Transactional
    public UploadCreateResponse create(Long userId, UploadCreateRequest request) {
        userStatusValidator.validateWritable(userId);
        UploadPurpose purpose = request.purpose();
        if (purpose.isAdminOnly() && !isAdmin(userId)) {
            throw new UploadForbiddenException();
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
        PresignedUpload presigned = imageStorage.presignPut(objectKey, contentType.getMimeType(), PRESIGNED_URL_TTL);
        return new UploadCreateResponse(
                upload.getId(),
                presigned.url(),
                Map.of("Content-Type", contentType.getMimeType()),
                LocalDateTime.ofInstant(presigned.expiresAt(), KST).truncatedTo(ChronoUnit.SECONDS));
    }

    /**
     * R2에 올라온 파일을 확인하고 메타데이터를 잘라 덮어쓴 뒤 COMPLETED로 바꾼다. 이미 확인한 업로드는 같은 응답을 돌려준다.
     * 크기·형식 위반이면 객체를 지운다. R2 입출력 동안 DB 트랜잭션을 잡지 않도록 상태 변경만 조건부 UPDATE로 한다.
     *
     * @throws UploadNotFoundException             없는 업로드, 다른 회원의 업로드, 삭제 중이거나 정리된 업로드
     * @throws UploadObjectMissingException        R2에 파일이 없는 경우
     * @throws UploadSizeExceededException         실제 파일이 purpose별 상한을 넘는 경우
     * @throws UploadContentTypeNotAllowedException 파일 시그니처가 선언한 형식과 다르거나 구조가 깨진 경우
     */
    public UploadCompleteResponse complete(Long userId, Long uploadId) {
        ImageUpload upload = findOwnedUpload(userId, uploadId);
        if (upload.isVerified()) {
            return UploadCompleteResponse.of(upload, imageStorage.publicUrl(upload.getObjectKey()));
        }

        String objectKey = upload.getObjectKey();
        long storedSize = imageStorage.findSize(objectKey).orElseThrow(UploadObjectMissingException::new);
        if (upload.getPurpose().exceedsMaxSize(storedSize)) {
            imageStorage.delete(objectKey);
            throw new UploadSizeExceededException();
        }

        byte[] content = imageStorage.read(objectKey);
        ImageContentType declaredType = ImageContentType.fromMimeType(upload.getContentType())
                .orElseThrow(UploadContentTypeNotAllowedException::new);
        byte[] stripped = stripMetadata(objectKey, content, declaredType);
        if (!Arrays.equals(stripped, content)) {
            imageStorage.write(objectKey, stripped, declaredType.getMimeType());
        }

        if (imageUploadRepository.markCompleted(uploadId, stripped.length, LocalDateTime.now()) == 0) {
            // 동시에 들어온 완료 요청이 먼저 처리했거나, 그사이 정리 대상이 됐다.
            ImageUpload current = findOwnedUpload(userId, uploadId);
            if (!current.isVerified()) {
                throw new UploadNotFoundException();
            }
            return UploadCompleteResponse.of(current, imageStorage.publicUrl(objectKey));
        }
        return new UploadCompleteResponse(uploadId, imageStorage.publicUrl(objectKey),
                declaredType.getMimeType(), stripped.length);
    }

    private byte[] stripMetadata(String objectKey, byte[] content, ImageContentType declaredType) {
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
        imageStorage.delete(objectKey);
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
