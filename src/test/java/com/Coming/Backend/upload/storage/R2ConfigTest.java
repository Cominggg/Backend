package com.Coming.Backend.upload.storage;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.core.client.config.ClientOverrideConfiguration;
import software.amazon.awssdk.services.s3.S3Client;

class R2ConfigTest {

    @Test
    void should_set_attempt_and_total_call_timeout_on_r2_client() {
        // given
        R2Config config = new R2Config("test-account", "key", "secret");

        // when
        try (S3Client client = config.r2Client()) {
            ClientOverrideConfiguration override = client.serviceClientConfiguration().overrideConfiguration();

            // then
            assertThat(override.apiCallAttemptTimeout()).contains(Duration.ofSeconds(10));
            assertThat(override.apiCallTimeout()).contains(Duration.ofSeconds(15));
        }
    }
}
