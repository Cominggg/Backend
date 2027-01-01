package com.Coming.Backend.auth.dto;

import java.time.LocalDateTime;

/**
 * @param profileImageUrl    프로필 사진 URL. 없으면 null
 * @param imageUploadEnabled 회원 사진 업로드(PROFILE·POST) 공개 여부. false면 웹·앱이 사진 등록·넣기 버튼을 숨긴다
 * @param provider           가입에 쓴 소셜 로그인. google, kakao, apple 중 하나
 * @param createdAt          계정 생성 일시. 첫 소셜 로그인 시각이라 가입 완료 시각과 다를 수 있다
 */
public record MeResponse(Long id, String nickname, Integer birthYear, String role, boolean agreedMarketing,
                         String profileImageUrl, boolean imageUploadEnabled, String provider, LocalDateTime createdAt) {
}
