package com.Coming.Backend.user.dto;

import com.Coming.Backend.concert.dto.ConcertArtistDto;

import java.time.LocalDate;
import java.util.List;

/**
 * @param hasSetlist setlist.fm 셋리스트와 매칭된 공연인지 여부. true여도 곡 목록은 비어 있을 수 있다
 */
public record ConcertHistoryResponse(
        Long id,
        List<ConcertArtistDto> artists,
        String title,
        LocalDate startDate,
        LocalDate endDate,
        String venue,
        String posterUrl,
        String status,
        boolean hasSetlist
) {
}
