package com.Coming.Backend.auth.dto;

/**
 * @param profileImageUrl    프로필 사진 URL. 없으면 null
 * @param imageUploadEnabled 회원 사진 업로드(PROFILE·POST) 공개 여부. false면 웹·앱이 사진 등록·넣기 버튼을 숨긴다
 */
public record MeResponse(Long id, String nickname, Integer birthYear, String role, boolean agreedMarketing,
                         String profileImageUrl, boolean imageUploadEnabled) {
}
