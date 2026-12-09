package com.Coming.Backend.upload.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 회원 사진 업로드(PROFILE·POST) 공개 여부 (image-policy.md "공개 순서"). 공개 시각은 KST로 적고 Asia/Seoul 기준으로
 * 비교한다. 공개 시각 정각부터 열린다. 서버 시간대 설정과 관계없이 같은 시각에 열린다.
 */
@Component
public class UserUploadOpenPolicy {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    private final LocalDateTime openAt;
    private final Clock clock;

    @Autowired
    public UserUploadOpenPolicy(@Value("${image.user-upload-open-at}") String openAt) {
        this(LocalDateTime.parse(openAt), Clock.system(KST));
    }

    UserUploadOpenPolicy(LocalDateTime openAt, Clock clock) {
        this.openAt = openAt;
        this.clock = clock.withZone(KST);
    }

    /**
     * 지금이 공개 시각 이후(같은 시각 포함)인지 확인한다.
     */
    public boolean isOpen() {
        return !LocalDateTime.now(clock).isBefore(openAt);
    }
}
