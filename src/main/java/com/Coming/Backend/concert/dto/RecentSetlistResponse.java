package com.Coming.Backend.concert.dto;

import java.util.List;

public record RecentSetlistResponse(
        ConcertSummaryResponse concert,
        int trackCount,
        List<SetlistTrackDto> previewTracks,
        String sourceUrl
) {
}
