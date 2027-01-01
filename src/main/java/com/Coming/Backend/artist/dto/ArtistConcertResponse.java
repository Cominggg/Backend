package com.Coming.Backend.artist.dto;

import java.time.LocalDate;

/**
 * @param hasSetlist setlist.fm 셋리스트와 매칭된 공연인지 여부. true여도 곡 목록은 비어 있을 수 있다
 */
public record ArtistConcertResponse(
        Long id,
        String title,
        LocalDate startDate,
        LocalDate endDate,
        String venue,
        // 포스터가 없으면 null
        String posterUrl,
        String status,
        boolean hasSetlist
) {
}
