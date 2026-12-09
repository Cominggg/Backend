package com.Coming.Backend.post.dto;

import com.Coming.Backend.post.entity.PostCategory;

import java.time.LocalDateTime;
import java.util.List;

public record PostDetailResponse(
        Long id,
        String authorNickname,
        // 작성자 프로필 사진 URL. 사진이 없거나 탈퇴 회원이면 null
        String authorProfileImageUrl,
        PostCategory category,
        String title,
        Object content,
        List<PostEntityTagResponse> entityTags,
        // 대표 공연 id. 응답 entityTags에 없는 공연(숨김·삭제)이면 null
        Long coverConcertId,
        Long recommendCount,
        Long viewCount,
        Long commentCount,
        Boolean isRecommended,
        boolean isAuthor,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
