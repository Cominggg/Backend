package com.Coming.Backend.auth.service;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 소셜 로그인 식별자(provider + provider_id)를 HMAC-SHA256으로 변환한다. 원래 값은 복원할 수 없다.
 * 키를 바꾸면 보관 중인 해시와 대조되지 않으므로 보관 기간(최대 1년) 안에는 바꾸지 않는다.
 */
@Component
public class WithdrawnIdentityHasher {

    private static final String ALGORITHM = "HmacSHA256";

    private final SecretKeySpec key;

    public WithdrawnIdentityHasher(@Value("${app.withdrawn-identity.hmac-key}") String hmacKey) {
        this.key = new SecretKeySpec(hmacKey.getBytes(StandardCharsets.UTF_8), ALGORITHM);
    }

    /**
     * @return 64자 소문자 16진수 해시
     */
    public String hash(String provider, String providerId) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(key);
            byte[] digest = mac.doFinal((provider + ":" + providerId).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC 계산 실패", e);
        }
    }
}
