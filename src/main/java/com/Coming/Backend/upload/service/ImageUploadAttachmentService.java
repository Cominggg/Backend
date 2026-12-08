package com.Coming.Backend.upload.service;

import com.Coming.Backend.upload.entity.ImageUpload;
import com.Coming.Backend.upload.entity.ImageUploadStatus;
import com.Coming.Backend.upload.entity.ImageUploadTargetType;
import com.Coming.Backend.upload.entity.UploadPurpose;
import com.Coming.Backend.upload.event.ImageUploadReleasedEvent;
import com.Coming.Backend.upload.event.UnrecordedImageReleasedEvent;
import com.Coming.Backend.upload.repository.ImageUploadRepository;
import com.Coming.Backend.upload.storage.ImageStorage;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 업로드한 이미지를 도메인(프로필·게시글·공지·공연 포스터)에 연결하고 해제한다 (image-policy.md "연결 규칙").
 * 도메인 저장 트랜잭션 안에서 호출한다. 해제한 업로드는 DELETING으로 바꾸고 커밋 직후 객체와 기록을 지운다.
 * <p>
 * 해제 대상은 항상 DB에 기록된 연결(target_type·target_id)에서 구하므로, 요청 본문의 URL로 다른 회원의 사진을 지울 수 없다.
 */
@Service
@RequiredArgsConstructor
public class ImageUploadAttachmentService {

    private final ImageUploadRepository imageUploadRepository;
    private final ImageStorage imageStorage;
    private final ApplicationEventPublisher eventPublisher;
    private final UserUploadOpenPolicy userUploadOpenPolicy;

    /**
     * 대상의 사진을 urls로 맞출 계획을 세운다. 읽기만 하므로 도메인의 다른 검사보다 먼저 불러 오류 순서를 지킬 수 있다.
     * <ul>
     *   <li>이미 이 대상에 연결된 업로드의 URL은 그대로 둔다 (올린 회원과 관계없이 통과)</li>
     *   <li>새 URL은 uploaderId 본인이 purpose로 올려 완료(COMPLETED)한 업로드여야 한다</li>
     *   <li>회원 사진(PROFILE·POST)을 새로 연결하는 것은 공개 시각 이후에만 된다. 발급 차단 전에 받아 둔 업로드로
     *       우회하지 못하게 연결 시점에도 확인한다</li>
     *   <li>이 대상에 연결돼 있었지만 urls에 없는 업로드는 해제 대상이다</li>
     * </ul>
     *
     * @param targetId  새로 만드는 대상이라 아직 id가 없으면 null
     * @param onInvalid 쓸 수 없는 URL(공개 이미지 도메인이 아님, 기록 없음, 다른 회원, purpose 불일치, 완료되지 않았거나
     *                  다른 곳에 연결됨)일 때 던질 예외
     */
    @Transactional(readOnly = true)
    public AttachmentPlan plan(ImageUploadTargetType targetType, Long targetId, Collection<String> urls,
            UploadPurpose purpose, Long uploaderId, Supplier<? extends RuntimeException> onInvalid) {
        Map<String, ImageUpload> attachedByKey = attachedUploads(targetType, targetId).stream()
                .collect(Collectors.toMap(ImageUpload::getObjectKey, Function.identity()));
        Set<String> requestedKeys = new LinkedHashSet<>();
        List<Long> newUploadIds = new ArrayList<>();
        for (String url : urls) {
            String objectKey = imageStorage.objectKeyOf(url).orElseThrow(onInvalid);
            if (!requestedKeys.add(objectKey) || attachedByKey.containsKey(objectKey)) {
                continue;
            }
            ImageUpload upload = imageUploadRepository.findByObjectKey(objectKey)
                    .filter(found -> found.isOwnedBy(uploaderId))
                    .filter(found -> found.getPurpose() == purpose)
                    .filter(found -> found.getStatus() == ImageUploadStatus.COMPLETED)
                    .orElseThrow(onInvalid);
            newUploadIds.add(upload.getId());
        }
        if (!newUploadIds.isEmpty() && !purpose.isAdminOnly() && !userUploadOpenPolicy.isOpen()) {
            throw onInvalid.get();
        }
        List<Long> releasedUploadIds = attachedByKey.values().stream()
                .filter(upload -> !requestedKeys.contains(upload.getObjectKey()))
                .map(ImageUpload::getId)
                .toList();
        return new AttachmentPlan(targetType, newUploadIds, releasedUploadIds, onInvalid);
    }

    /**
     * 계획대로 새 업로드를 targetId에 연결하고 빠진 업로드를 해제한다. 계획 뒤에 다른 요청이 같은 업로드를 먼저
     * 연결했으면(조건부 갱신 0건) 계획의 예외를 던져 도메인 트랜잭션을 되돌린다.
     */
    @Transactional
    public void apply(AttachmentPlan plan, Long targetId) {
        LocalDateTime now = LocalDateTime.now();
        // 행 잠금을 항상 id 오름차순으로 잡는다. 같은 사진들을 다른 순서로 넣는 두 요청이나 id 순으로 갱신하는
        // 정리 배치와 겹쳐도 서로 반대 순서로 잠금을 기다리는 교착이 생기지 않는다
        for (Long uploadId : plan.newUploadIds().stream().sorted().toList()) {
            if (imageUploadRepository.markAttached(uploadId, plan.targetType(), targetId, now) == 0) {
                throw plan.onInvalid().get();
            }
        }
        markDeleting(plan.releasedUploadIds());
    }

    /**
     * plan과 apply를 한 번에 한다. 대상 id가 이미 있고 오류 순서를 따로 맞출 필요가 없을 때 쓴다.
     */
    @Transactional
    public void sync(ImageUploadTargetType targetType, Long targetId, Collection<String> urls,
            UploadPurpose purpose, Long uploaderId, Supplier<? extends RuntimeException> onInvalid) {
        apply(plan(targetType, targetId, urls, purpose, uploaderId, onInvalid), targetId);
    }

    /**
     * 대상에 연결된 업로드를 모두 해제한다 (게시글·공지 삭제, 프로필 사진 삭제, 탈퇴).
     */
    @Transactional
    public void releaseAll(ImageUploadTargetType targetType, Long targetId) {
        markDeleting(attachedUploads(targetType, targetId).stream().map(ImageUpload::getId).toList());
    }

    /**
     * 업로드 기록 없이 저장된 객체(Data가 옮긴 공연 포스터)가 도메인에서 빠졌으면 커밋 직후 객체를 지운다.
     * 공개 이미지 도메인 URL이고 키가 allowedKeyPrefix로 시작하며 업로드 기록이 없을 때만 지운다.
     * 업로드 기록이 있는 객체는 {@link #releaseAll}·{@link #apply}로 해제한다.
     */
    @Transactional(readOnly = true)
    public void releaseUnrecorded(String url, String allowedKeyPrefix) {
        imageStorage.objectKeyOf(url)
                .filter(objectKey -> objectKey.startsWith(allowedKeyPrefix))
                .filter(objectKey -> imageUploadRepository.findByObjectKey(objectKey).isEmpty())
                .ifPresent(objectKey -> eventPublisher.publishEvent(new UnrecordedImageReleasedEvent(objectKey)));
    }

    private List<ImageUpload> attachedUploads(ImageUploadTargetType targetType, Long targetId) {
        if (targetId == null) {
            return List.of();
        }
        return imageUploadRepository.findByTargetTypeAndTargetIdAndStatus(
                targetType, targetId, ImageUploadStatus.ATTACHED);
    }

    private void markDeleting(List<Long> uploadIds) {
        if (uploadIds.isEmpty()) {
            return;
        }
        imageUploadRepository.markDeletingAttached(uploadIds);
        eventPublisher.publishEvent(new ImageUploadReleasedEvent(uploadIds));
    }

    /**
     * {@link #plan}의 결과. newUploadIds는 새로 연결할 업로드, releasedUploadIds는 해제할 업로드다.
     */
    public record AttachmentPlan(ImageUploadTargetType targetType, List<Long> newUploadIds,
            List<Long> releasedUploadIds, Supplier<? extends RuntimeException> onInvalid) {
    }
}
