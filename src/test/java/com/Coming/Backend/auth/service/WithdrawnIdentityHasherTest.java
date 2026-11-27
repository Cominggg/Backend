package com.Coming.Backend.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class WithdrawnIdentityHasherTest {

    private static final String HMAC_KEY = "test-withdrawn-identity-hmac-key-32bytes-min";

    private final WithdrawnIdentityHasher hasher = new WithdrawnIdentityHasher(HMAC_KEY);

    @Test
    void should_return_64_lowercase_hex_chars_when_hash() {
        // given & when
        String hash = hasher.hash("google", "123");

        // then
        assertThat(hash).hasSize(64).matches("[0-9a-f]{64}");
    }

    @Test
    void should_return_same_hash_when_same_input_and_key_given() {
        // given
        WithdrawnIdentityHasher another = new WithdrawnIdentityHasher(HMAC_KEY);

        // when
        String first = hasher.hash("google", "123");
        String second = another.hash("google", "123");

        // then
        assertThat(first).isEqualTo(second);
    }

    @Test
    void should_return_different_hash_when_provider_differs() {
        // given & when
        String google = hasher.hash("google", "123");
        String kakao = hasher.hash("kakao", "123");

        // then
        assertThat(google).isNotEqualTo(kakao);
    }

    @Test
    void should_return_different_hash_when_provider_id_differs() {
        // given & when
        String first = hasher.hash("google", "123");
        String second = hasher.hash("google", "456");

        // then
        assertThat(first).isNotEqualTo(second);
    }

    @Test
    void should_return_different_hash_when_key_differs() {
        // given
        WithdrawnIdentityHasher otherKeyHasher = new WithdrawnIdentityHasher("other-withdrawn-identity-hmac-key-32bytes-min");

        // when
        String first = hasher.hash("google", "123");
        String second = otherKeyHasher.hash("google", "123");

        // then
        assertThat(first).isNotEqualTo(second);
    }

    @Test
    void should_match_known_hmac_sha256_vector_when_hash() {
        // given
        // printf 'google:123' | openssl dgst -sha256 -hmac 'test-withdrawn-identity-hmac-key-32bytes-min'
        String expected = "a9271e168b0446c8e15cbeafa004e94350740cb994de975c2bb5984e149e1c0f";

        // when
        String hash = hasher.hash("google", "123");

        // then
        assertThat(hash).isEqualTo(expected);
    }

    @Test
    void should_throw_illegal_state_exception_when_key_is_31_bytes() {
        // given
        String key = "a".repeat(31);

        // when & then
        assertThatThrownBy(() -> new WithdrawnIdentityHasher(key))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void should_create_hasher_when_key_is_exactly_32_bytes() {
        // given
        String key = "a".repeat(32);

        // when & then
        assertThatCode(() -> new WithdrawnIdentityHasher(key))
                .doesNotThrowAnyException();
    }

    @Test
    void should_throw_illegal_state_exception_when_key_is_empty() {
        // given
        String key = "";

        // when & then
        assertThatThrownBy(() -> new WithdrawnIdentityHasher(key))
                .isInstanceOf(IllegalStateException.class);
    }
}
