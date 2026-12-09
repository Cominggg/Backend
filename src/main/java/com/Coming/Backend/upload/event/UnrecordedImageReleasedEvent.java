package com.Coming.Backend.upload.event;

/**
 * 업로드 기록 없이 저장된 객체(Data가 R2로 옮긴 공연 포스터)가 도메인에서 빠졌다. 커밋 후 객체를 지운다.
 */
public record UnrecordedImageReleasedEvent(String objectKey) {
}
