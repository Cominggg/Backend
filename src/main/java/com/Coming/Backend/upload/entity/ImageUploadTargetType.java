package com.Coming.Backend.upload.entity;

/**
 * ATTACHED 업로드가 연결된 대상 (image-policy.md "연결 규칙"). target_id는 각각 user.id·post.id·notice.id·concert.id.
 */
public enum ImageUploadTargetType {
    USER_PROFILE, POST, NOTICE, CONCERT_POSTER
}
