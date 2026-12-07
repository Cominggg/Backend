package com.Coming.Backend.upload.service;

import com.Coming.Backend.common.exception.InvalidInputException;
import com.Coming.Backend.upload.entity.ImageUpload;
import com.Coming.Backend.upload.entity.ImageUploadStatus;
import com.Coming.Backend.upload.entity.UploadPurpose;
import com.Coming.Backend.upload.event.ImageUploadReleasedEvent;
import com.Coming.Backend.upload.repository.ImageUploadRepository;
import com.Coming.Backend.upload.storage.ImageStorage;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 업로드한 이미지를 도메인(프로필·게시글·공지·공연)에 연결하고 해제한다. 도메인 저장 트랜잭션 안에서 호출한다.
 */
@Service
@RequiredArgsConstructor
public class ImageUploadAttachmentService {

    private final ImageUploadRepository imageUploadRepository;
    private final ImageStorage imageStorage;
    private final ApplicationEventPublisher eventPublisher;

    /**
     * 공개 URL의 업로드를 ATTACHED로 바꾼다. 본인이 같은 purpose로 올려 완료(COMPLETED)한 업로드만 연결할 수 있고,
     * 이미 연결된 업로드는 다시 연결할 수 없다 (업로드 1건은 한 곳에만 연결). 수정 시에는 새로 추가된 URL만 넘긴다.
     *
     * @throws InvalidInputException 공개 도메인 URL이 아니거나, 기록이 없거나, 다른 회원·다른 purpose이거나, COMPLETED가 아닌 경우
     */
    @Transactional
    public void attach(Long userId, String url, UploadPurpose purpose) {
        ImageUpload upload = imageStorage.objectKeyOf(url)
                .flatMap(imageUploadRepository::findByObjectKey)
                .filter(found -> found.isOwnedBy(userId))
                .filter(found -> found.getPurpose() == purpose)
                .orElseThrow(InvalidInputException::new);
        if (imageUploadRepository.markAttached(upload.getId(), LocalDateTime.now()) == 0) {
            throw new InvalidInputException();
        }
    }

    /**
     * 도메인에서 빠진 이미지의 업로드를 DELETING으로 바꾸고, 커밋 직후 객체와 기록을 지운다.
     * 업로드 기록이 없는 URL(외부 URL, Data가 수집한 포스터)과 ATTACHED가 아닌 업로드는 건너뛴다.
     * <p>
     * 회원 범위를 확인하지 않으므로, 호출하는 쪽은 "빠진 URL"을 반드시 <b>서버에 저장된 이전 값</b>(이전 본문·이전 프로필
     * URL)과 새 값을 비교해 구해야 한다. 요청 본문의 URL을 그대로 넘기면 다른 회원의 사진을 지울 수 있다.
     */
    @Transactional
    public void release(Collection<String> urls) {
        List<String> objectKeys = urls.stream()
                .map(imageStorage::objectKeyOf)
                .flatMap(Optional::stream)
                .toList();
        if (objectKeys.isEmpty()) {
            return;
        }
        List<Long> uploadIds = imageUploadRepository
                .findByObjectKeyInAndStatus(objectKeys, ImageUploadStatus.ATTACHED).stream()
                .map(ImageUpload::getId)
                .toList();
        if (uploadIds.isEmpty()) {
            return;
        }
        imageUploadRepository.markDeletingAttached(uploadIds);
        eventPublisher.publishEvent(new ImageUploadReleasedEvent(uploadIds));
    }
}
