package com.Coming.Backend.upload.storage;

import java.net.URI;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/**
 * Cloudflare R2 S3 호환 클라이언트. 엔드포인트는 {@code https://{accountId}.r2.cloudflarestorage.com},
 * 리전은 R2 규칙대로 {@code auto}, 경로 방식 주소를 쓴다.
 */
@Configuration
public class R2Config {

    private static final Region R2_REGION = Region.of("auto");

    private final URI endpoint;
    private final StaticCredentialsProvider credentialsProvider;
    private final S3Configuration s3Configuration = S3Configuration.builder()
            .pathStyleAccessEnabled(true)
            .build();

    public R2Config(@Value("${r2.account-id}") String accountId,
            @Value("${r2.access-key-id}") String accessKeyId,
            @Value("${r2.secret-access-key}") String secretAccessKey) {
        this.endpoint = URI.create("https://" + accountId + ".r2.cloudflarestorage.com");
        this.credentialsProvider = StaticCredentialsProvider.create(
                AwsBasicCredentials.create(accessKeyId, secretAccessKey));
    }

    @Bean(destroyMethod = "close")
    public S3Client r2Client() {
        return S3Client.builder()
                .endpointOverride(endpoint)
                .region(R2_REGION)
                .credentialsProvider(credentialsProvider)
                .serviceConfiguration(s3Configuration)
                .build();
    }

    @Bean(destroyMethod = "close")
    public S3Presigner r2Presigner() {
        return S3Presigner.builder()
                .endpointOverride(endpoint)
                .region(R2_REGION)
                .credentialsProvider(credentialsProvider)
                .serviceConfiguration(s3Configuration)
                .build();
    }
}
