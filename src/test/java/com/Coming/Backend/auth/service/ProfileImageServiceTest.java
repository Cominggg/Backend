package com.Coming.Backend.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.Coming.Backend.auth.entity.User;
import com.Coming.Backend.auth.entity.UserRole;
import com.Coming.Backend.auth.entity.UserStatus;
import com.Coming.Backend.auth.exception.ProfileImageInvalidException;
import com.Coming.Backend.common.exception.ErrorCode;
import com.Coming.Backend.upload.entity.ImageUploadTargetType;
import com.Coming.Backend.upload.entity.UploadPurpose;
import com.Coming.Backend.upload.service.ImageUploadAttachmentService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ProfileImageServiceTest {

    private static final Long USER_ID = 1L;
    private static final String OLD_URL = "https://img.comingg.com/profiles/2026/12/old.webp";
    private static final String NEW_URL = "https://img.comingg.com/profiles/2026/12/new.webp";

    @InjectMocks
    private ProfileImageService profileImageService;

    @Mock
    private ImageUploadAttachmentService imageUploadAttachmentService;

    @Test
    void should_attach_new_upload_and_change_url_when_new_image_given() {
        // given
        User user = userWithProfileImage(OLD_URL);

        // when
        profileImageService.change(user, NEW_URL);

        // then
        verify(imageUploadAttachmentService).sync(eq(ImageUploadTargetType.USER_PROFILE), eq(USER_ID),
                eq(List.of(NEW_URL)), eq(UploadPurpose.PROFILE), eq(USER_ID), any());
        assertThat(user.getProfileImageUrl()).isEqualTo(NEW_URL);
    }

    @Test
    void should_do_nothing_when_same_url_as_current_given() {
        // given
        User user = userWithProfileImage(OLD_URL);

        // when
        profileImageService.change(user, OLD_URL);

        // then
        verifyNoInteractions(imageUploadAttachmentService);
        assertThat(user.getProfileImageUrl()).isEqualTo(OLD_URL);
    }

    @Test
    void should_keep_current_url_when_upload_unusable() {
        // given
        User user = userWithProfileImage(OLD_URL);
        willThrow(new ProfileImageInvalidException()).given(imageUploadAttachmentService)
                .sync(any(), any(), any(), any(), any(), any());

        // when & then
        assertThatThrownBy(() -> profileImageService.change(user, NEW_URL))
                .isInstanceOf(ProfileImageInvalidException.class)
                .hasMessage(ErrorCode.PROFILE_IMAGE_INVALID.getMessage());
        assertThat(user.getProfileImageUrl()).isEqualTo(OLD_URL);
    }

    @Test
    void should_release_profile_uploads_and_clear_url_when_removed() {
        // given
        User user = userWithProfileImage(OLD_URL);

        // when
        profileImageService.remove(user);

        // then
        verify(imageUploadAttachmentService).releaseAll(ImageUploadTargetType.USER_PROFILE, USER_ID);
        assertThat(user.getProfileImageUrl()).isNull();
    }

    private static User userWithProfileImage(String url) {
        User user = User.builder()
                .id(USER_ID)
                .nickname("테스터")
                .role(UserRole.USER)
                .status(UserStatus.ACTIVE)
                .provider("google")
                .providerId("google-1")
                .build();
        user.changeProfileImage(url);
        return user;
    }
}
