package com.Coming.Backend.auth.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class WithdrawnIdentityHasherTest {

    private static final String HMAC_KEY = "test-key";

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
        WithdrawnIdentityHasher otherKeyHasher = new WithdrawnIdentityHasher("other-key");

        // when
        String first = hasher.hash("google", "123");
        String second = otherKeyHasher.hash("google", "123");

        // then
        assertThat(first).isNotEqualTo(second);
    }

    @Test
    void should_match_known_hmac_sha256_vector_when_hash() {
        // given
        // printf 'google:123' | openssl dgst -sha256 -hmac 'test-key'
        String expected = "02635ef37907ad5c9a2905936f48607ee5da78d29b896c9db963e4bf936f0ffd";

        // when
        String hash = hasher.hash("google", "123");

        // then
        assertThat(hash).isEqualTo(expected);
    }
}
