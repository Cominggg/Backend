package com.Coming.Backend.auth.service;

import com.Coming.Backend.auth.entity.User;
import com.Coming.Backend.auth.exception.ProfileImageInvalidException;
import com.Coming.Backend.upload.entity.ImageUploadTargetType;
import com.Coming.Backend.upload.entity.UploadPurpose;
import com.Coming.Backend.upload.service.ImageUploadAttachmentService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 회원 프로필 사진을 바꾸고 지운다. 본인 변경·삭제, 관리자 삭제, 탈퇴가 같은 로직을 쓴다.
 * 이전 사진은 커밋 직후 R2 객체와 업로드 기록을 지운다 (image-policy.md "파기").
 * 호출하는 쪽은 회원 행을 잠근 채(UserRepository.findByIdForUpdate) 넘겨야 한다. 탈퇴·관리자 삭제·동시 변경이
 * 겹치면 한쪽이 연결하는 사이 다른 쪽이 해제할 사진을 못 봐 파기가 빠질 수 있다.
 */
@Service
@RequiredArgsConstructor
public class ProfileImageService {

    private final ImageUploadAttachmentService imageUploadAttachmentService;

    /**
     * 본인이 올린 PROFILE 업로드로 프로필 사진을 바꾼다. 현재 사진과 같은 URL이면 아무것도 바꾸지 않는다.
     *
     * @throws ProfileImageInvalidException 공개 이미지 URL이 아니거나, 기록이 없거나, 다른 회원·다른 purpose의 업로드이거나,
     *                                      완료되지 않았거나 이미 다른 곳에 연결된 업로드인 경우
     */
    @Transactional
    public void change(User user, String imageUrl) {
        if (imageUrl.equals(user.getProfileImageUrl())) {
            return;
        }
        imageUploadAttachmentService.sync(ImageUploadTargetType.USER_PROFILE, user.getId(), List.of(imageUrl),
                UploadPurpose.PROFILE, user.getId(), ProfileImageInvalidException::new);
        user.changeProfileImage(imageUrl);
    }

    /**
     * 프로필 사진을 지운다. 사진이 없어도 성공한다.
     */
    @Transactional
    public void remove(User user) {
        imageUploadAttachmentService.releaseAll(ImageUploadTargetType.USER_PROFILE, user.getId());
        user.removeProfileImage();
    }
}
