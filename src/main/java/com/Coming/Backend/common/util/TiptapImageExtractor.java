package com.Coming.Backend.common.util;

import com.Coming.Backend.common.exception.ContentInvalidFormatException;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 검증을 마친 본문(TiptapContentValidator 결과)에서 사진 src를 본문 순서대로 뽑는다.
 * 사진이 10장을 넘거나 같은 src가 두 번 나오면 거부한다 (post-content.md "사진").
 */
public final class TiptapImageExtractor {

    private static final int MAX_IMAGE_COUNT = 10;

    private TiptapImageExtractor() {
    }

    public static List<String> extract(Map<String, Object> doc) {
        List<String> sources = new ArrayList<>();
        if (doc.get("content") instanceof List<?> blocks) {
            for (Object block : blocks) {
                // 사진은 최상위 블록에만 있다 (스키마 검증에서 보장)
                if (block instanceof Map<?, ?> node && "image".equals(node.get("type"))
                        && node.get("attrs") instanceof Map<?, ?> attrs) {
                    sources.add((String) attrs.get("src"));
                }
            }
        }
        Set<String> uniqueSources = new HashSet<>(sources);
        if (sources.size() > MAX_IMAGE_COUNT || uniqueSources.size() != sources.size()) {
            throw new ContentInvalidFormatException();
        }
        return sources;
    }
}
