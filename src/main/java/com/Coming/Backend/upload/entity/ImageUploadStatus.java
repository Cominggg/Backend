package com.Coming.Backend.upload.entity;

/**
 * 업로드 수명 주기 (image-policy.md "수명 주기").
 * PENDING(URL 발급) → COMPLETED(파일 확인) → ATTACHED(도메인 연결) → DELETING(삭제 대상) → 객체·기록 삭제.
 */
public enum ImageUploadStatus {
    PENDING, COMPLETED, ATTACHED, DELETING
}
