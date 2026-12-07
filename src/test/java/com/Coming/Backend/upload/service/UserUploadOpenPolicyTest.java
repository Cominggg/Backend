package com.Coming.Backend.upload.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

class UserUploadOpenPolicyTest {

    private static final LocalDateTime OPEN_AT = LocalDateTime.of(2027, 1, 9, 0, 0, 0);

    @Test
    void should_be_closed_when_one_second_before_open_time_in_kst() {
        // given
        UserUploadOpenPolicy policy = new UserUploadOpenPolicy(OPEN_AT, clockAt("2027-01-08T14:59:59Z"));

        // when & then
        assertThat(policy.isOpen()).isFalse();
    }

    @Test
    void should_be_open_when_exactly_open_time_in_kst() {
        // given
        UserUploadOpenPolicy policy = new UserUploadOpenPolicy(OPEN_AT, clockAt("2027-01-08T15:00:00Z"));

        // when & then
        assertThat(policy.isOpen()).isTrue();
    }

    @Test
    void should_compare_in_kst_when_clock_zone_is_utc() {
        // given: UTC 2027-01-08T20:00은 KST 2027-01-09T05:00 (UTC 기준으로 비교하면 아직 닫힘)
        UserUploadOpenPolicy policy = new UserUploadOpenPolicy(OPEN_AT,
                Clock.fixed(Instant.parse("2027-01-08T20:00:00Z"), ZoneId.of("UTC")));

        // when & then
        assertThat(policy.isOpen()).isTrue();
    }

    @Test
    void should_parse_configured_default_value() {
        // given
        UserUploadOpenPolicy policy = new UserUploadOpenPolicy("2027-01-09T00:00:00");

        // when & then
        assertThat(policy.isOpen()).isEqualTo(!LocalDateTime.now(ZoneId.of("Asia/Seoul")).isBefore(OPEN_AT));
    }

    private static Clock clockAt(String instant) {
        return Clock.fixed(Instant.parse(instant), ZoneId.of("UTC"));
    }
}
