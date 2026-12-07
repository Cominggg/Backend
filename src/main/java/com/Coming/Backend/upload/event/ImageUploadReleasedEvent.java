package com.Coming.Backend.upload.event;

import java.util.List;

/**
 * 도메인에서 빠져 DELETING이 된 업로드. 커밋 후 객체와 기록을 지운다.
 */
public record ImageUploadReleasedEvent(List<Long> uploadIds) {
}
