package com.Coming.Backend.upload.entity;

import java.util.Arrays;
import java.util.Optional;
import lombok.Getter;

/**
 * 업로드를 허용하는 이미지 형식.
 */
@Getter
public enum ImageContentType {

    JPEG("image/jpeg", "jpg"),
    PNG("image/png", "png"),
    WEBP("image/webp", "webp");

    private final String mimeType;
    private final String extension;

    ImageContentType(String mimeType, String extension) {
        this.mimeType = mimeType;
        this.extension = extension;
    }

    public static Optional<ImageContentType> fromMimeType(String mimeType) {
        return Arrays.stream(values())
                .filter(type -> type.mimeType.equals(mimeType))
                .findFirst();
    }
}
