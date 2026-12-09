package com.Coming.Backend.auth.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * @param imageUrl purpose=PROFILE 업로드의 complete 응답 url
 */
public record ProfileImageUpdateRequest(@NotBlank String imageUrl) {
}
