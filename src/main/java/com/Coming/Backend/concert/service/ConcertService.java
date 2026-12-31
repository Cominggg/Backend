package com.Coming.Backend.concert.service;

import com.Coming.Backend.artist.entity.Artist;
import com.Coming.Backend.artist.entity.ArtistAlias;
import com.Coming.Backend.artist.entity.UserFollowArtist;
import com.Coming.Backend.artist.repository.ArtistAliasRepository;
import com.Coming.Backend.artist.repository.ArtistRepository;
import com.Coming.Backend.artist.repository.UserFollowArtistRepository;
import com.Coming.Backend.calendar.entity.UserConcertCalendar;
import com.Coming.Backend.calendar.repository.UserConcertCalendarRepository;
import com.Coming.Backend.common.response.PageResponse;
import com.Coming.Backend.common.util.LikeEscapeUtils;
import com.Coming.Backend.concert.dto.ArtistSummary;
import com.Coming.Backend.concert.dto.ConcertDetailResponse;
import com.Coming.Backend.concert.dto.ConcertStatsResponse;
import com.Coming.Backend.concert.dto.ConcertSummaryResponse;
import com.Coming.Backend.concert.dto.RecentSetlistResponse;
import com.Coming.Backend.concert.dto.SetlistResponse;
import com.Coming.Backend.concert.dto.TicketLinkDto;
import com.Coming.Backend.concert.entity.ConcertStatus;
import com.Coming.Backend.concert.entity.Concert;
import com.Coming.Backend.concert.entity.ConcertArtist;
import com.Coming.Backend.concert.entity.Setlist;
import com.Coming.Backend.concert.client.SetlistFmClient;
import com.Coming.Backend.concert.exception.ConcertNotFoundException;
import com.Coming.Backend.concert.exception.SetlistUnavailableException;
import com.Coming.Backend.concert.repository.ConcertArtistRepository;
import com.Coming.Backend.concert.repository.ConcertBookingLinkRepository;
import com.Coming.Backend.concert.repository.ConcertRepository;
import com.Coming.Backend.concert.repository.SetlistRepository;
import com.Coming.Backend.concert.repository.SetlistCacheRepository;
import com.Coming.Backend.rating.dto.RatingSummary;
import com.Coming.Backend.rating.entity.RatingTargetType;
import com.Coming.Backend.rating.service.RatingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BinaryOperator;
import java.util.stream.Collectors;

import static com.Coming.Backend.concert.entity.ConcertStatus.ENDED;
import static com.Coming.Backend.concert.entity.ConcertStatus.EXCLUDED;
import static com.Coming.Backend.concert.entity.ConcertStatus.ONGOING;
import static com.Coming.Backend.concert.entity.ConcertStatus.PENDING;
import static com.Coming.Backend.concert.entity.ConcertStatus.UPCOMING;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ConcertService {

    private static final List<ConcertStatus> HIDDEN_STATUSES = List.of(EXCLUDED, PENDING);
    private static final List<ConcertStatus> POPULAR_STATUSES = List.of(UPCOMING, ONGOING);
    private static final SetlistResponse EMPTY_SETLIST = new SetlistResponse(List.of(), null);
    private static final int RECENT_SETLIST_EXTRA_CANDIDATES = 2;
    private static final int RECENT_SETLIST_PREVIEW_TRACKS = 3;
    private static final int RECENT_SETLIST_CONCURRENCY = 2;
    private static final Duration RECENT_SETLIST_DEADLINE = Duration.ofSeconds(4);

    private final ConcertRepository concertRepository;
    private final ConcertArtistRepository concertArtistRepository;
    private final ConcertBookingLinkRepository concertBookingLinkRepository;
    private final ArtistRepository artistRepository;
    private final ArtistAliasRepository artistAliasRepository;
    private final UserConcertCalendarRepository userConcertCalendarRepository;
    private final UserFollowArtistRepository userFollowArtistRepository;
    private final SetlistRepository setlistRepository;
    private final SetlistCacheRepository setlistCacheRepository;
    private final SetlistFmClient setlistFmClient;
    private final RatingService ratingService;
    private final PlatformTransactionManager transactionManager;

    // setlist.fm의 초당 호출 제한 때문에 요청마다가 아니라 서버 전체에서 동시 호출 수를 묶는다
    private final ExecutorService recentSetlistExecutor = Executors.newFixedThreadPool(
            RECENT_SETLIST_CONCURRENCY, Thread.ofPlatform().daemon().name("recent-setlist-", 0).factory());

    /**
     * 예정·진행 중 공연을 조회수 순으로 최대 10건 반환한다. 모자라도 종료·취소 공연으로 채우지 않는다.
     *
     * @param userId 인증 사용자 ID (null이면 isInCalendar 전부 false)
     */
    public List<ConcertSummaryResponse> getPopularConcerts(Long userId) {
        List<Concert> concerts = concertRepository.findTop10Popular(POPULAR_STATUSES);
        return toConcertSummaryList(concerts, userId);
    }

    /**
     * 티켓 오픈 예정 공연 목록을 최대 20건 반환한다. ticketOpenAt ASC 정렬.
     *
     * @param userId    인증 사용자 ID (null이면 isInCalendar 전부 false)
     * @param following true이면 팔로잉 아티스트 공연만 반환
     */
    public List<ConcertSummaryResponse> getTicketingConcerts(Long userId, boolean following) {
        LocalDateTime now = LocalDateTime.now();
        Pageable limit = PageRequest.of(0, 20);
        List<Concert> concerts;
        if (following) {
            List<Long> artistIds = userFollowArtistRepository.findByUserId(userId).stream()
                    .map(UserFollowArtist::getArtistId)
                    .toList();
            if (artistIds.isEmpty()) {
                return List.of();
            }
            concerts = concertRepository.findUpcomingTicketingByArtistIds(now, HIDDEN_STATUSES, artistIds, limit);
        } else {
            concerts = concertRepository.findUpcomingTicketing(now, HIDDEN_STATUSES, limit);
        }
        return toConcertSummaryList(concerts, userId);
    }

    /**
     * 공연에 매칭된 setlist.fm 셋리스트를 캐시 또는 setlist.fm에서 조회해 반환한다.
     * 매칭이 없거나 setlist.fm에서 삭제된 셋리스트이면 빈 tracks를 반환한다.
     * 삭제된 셋리스트의 빈 결과도 캐시해 TTL 동안 setlist.fm을 다시 호출하지 않는다.
     *
     * @throws ConcertNotFoundException    공연 ID가 존재하지 않는 경우
     * @throws SetlistUnavailableException 캐시가 없고 setlist.fm 조회에 실패한 경우
     */
    // setlist.fm 호출(최대 3초) 동안 DB 커넥션을 잡고 있지 않도록 트랜잭션 밖에서 실행한다.
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public SetlistResponse getSetlist(Long concertId) {
        Optional<Setlist> matched = setlistRepository.findFirstByConcertIdOrderByCollectedAtDesc(concertId);
        if (matched.isEmpty()) {
            if (!concertRepository.existsById(concertId)) {
                throw new ConcertNotFoundException();
            }
            return EMPTY_SETLIST;
        }
        return loadSetlist(matched.get().getSetlistFmId());
    }

    private SetlistResponse loadSetlist(String setlistFmId) {
        Optional<SetlistResponse> cached = setlistCacheRepository.find(setlistFmId);
        if (cached.isPresent()) {
            return cached.get();
        }
        SetlistResponse fetched = setlistFmClient.getSetlist(setlistFmId).orElse(EMPTY_SETLIST);
        setlistCacheRepository.save(setlistFmId, fetched);
        return fetched;
    }

    /**
     * 셋리스트가 매칭된 최근 종료 공연을 앞 3곡과 함께 최대 size건 반환한다. endDate DESC, id DESC 정렬.
     * 곡이 없거나, 조회에 실패했거나, 제한 시간 안에 조회되지 않은 공연은 뺀다.
     *
     * @param userId 인증 사용자 ID (null이면 isInCalendar 전부 false)
     */
    // setlist.fm 응답을 기다리는 동안 DB 커넥션을 잡고 있지 않도록 트랜잭션 밖에서 실행한다.
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public List<RecentSetlistResponse> getRecentSetlists(int size, Long userId) {
        List<Concert> candidates = concertRepository.findRecentWithSetlist(
                ENDED, PageRequest.of(0, size + RECENT_SETLIST_EXTRA_CANDIDATES));
        if (candidates.isEmpty()) {
            return List.of();
        }
        Map<Long, SetlistResponse> setlists = loadRecentSetlists(candidates, size);
        List<Concert> concerts = candidates.stream()
                .filter(concert -> setlists.containsKey(concert.getId()))
                .toList();
        // 트랜잭션 없이 조회하면 첫 조회의 커넥션을 쥔 채 다음 조회가 커넥션을 하나 더 잡아 풀이 교착될 수 있다
        TransactionTemplate readOnlyTransaction = new TransactionTemplate(transactionManager);
        readOnlyTransaction.setReadOnly(true);
        return readOnlyTransaction.execute(status -> toConcertSummaryList(concerts, userId)).stream()
                .map(concert -> {
                    SetlistResponse setlist = setlists.get(concert.id());
                    return new RecentSetlistResponse(
                            concert,
                            setlist.tracks().size(),
                            setlist.tracks().stream().limit(RECENT_SETLIST_PREVIEW_TRACKS).toList(),
                            setlist.sourceUrl());
                })
                .toList();
    }

    /**
     * 후보 순서대로 곡이 있는 셋리스트를 최대 size건 모은다. 키는 공연 ID.
     */
    private Map<Long, SetlistResponse> loadRecentSetlists(List<Concert> candidates, int size) {
        long deadline = System.nanoTime() + RECENT_SETLIST_DEADLINE.toNanos();
        Map<Long, Future<SetlistResponse>> futures = submitSetlistLoads(candidates);
        Map<Long, SetlistResponse> setlists = new LinkedHashMap<>();
        try {
            for (Map.Entry<Long, Future<SetlistResponse>> entry : futures.entrySet()) {
                if (setlists.size() == size) {
                    break;
                }
                try {
                    SetlistResponse setlist = entry.getValue().get(deadline - System.nanoTime(), TimeUnit.NANOSECONDS);
                    if (!setlist.tracks().isEmpty()) {
                        setlists.put(entry.getKey(), setlist);
                    }
                } catch (ExecutionException | TimeoutException e) {
                    log.warn("최근 셋리스트에서 제외 — concertId: {}, error: {}", entry.getKey(), e.toString());
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            // 대기 중인 조회만 취소한다. 이미 시작한 조회는 끝까지 실행해 다음 요청이 쓸 캐시를 채운다
            futures.values().forEach(future -> future.cancel(false));
        }
        return setlists;
    }

    private Map<Long, Future<SetlistResponse>> submitSetlistLoads(List<Concert> candidates) {
        List<Long> concertIds = candidates.stream().map(Concert::getId).toList();
        Map<Long, Setlist> latestSetlists = setlistRepository.findByConcertIdIn(concertIds).stream()
                .collect(Collectors.toMap(Setlist::getConcertId, setlist -> setlist,
                        BinaryOperator.maxBy(Comparator.comparing(Setlist::getCollectedAt))));
        Map<Long, Future<SetlistResponse>> futures = new LinkedHashMap<>();
        for (Long concertId : concertIds) {
            Setlist matched = latestSetlists.get(concertId);
            if (matched == null) {
                continue;
            }
            String setlistFmId = matched.getSetlistFmId();
            // 캐시에 있으면 다른 요청의 느린 조회 뒤에서 기다리지 않도록 바로 꺼낸다
            futures.put(concertId, setlistCacheRepository.find(setlistFmId)
                    .<Future<SetlistResponse>>map(CompletableFuture::completedFuture)
                    .orElseGet(() -> recentSetlistExecutor.submit(() -> loadSetlist(setlistFmId))));
        }
        return futures;
    }

    /**
     * 특정 연월의 공연 건수를 반환한다.
     */
    public ConcertStatsResponse getConcertStats(int year, int month) {
        int count = concertRepository.countByYearAndMonth(year, month);
        return new ConcertStatsResponse(count);
    }

    /**
     * 공연 목록을 q·status·inCalendar·followedOnly·ticketOpenPending 조건으로 조회한다.
     *
     * <p>모든 필터는 AND로 조합된다. EXCLUDED·PENDING은 항상 숨겨지므로 status로 요청해도 빈 페이지가 반환된다.</p>
     *
     * @param q                 검색어 (공연명, 아티스트명, alias 대소문자 무시 부분 일치). null·공백이면 텍스트 조건 없이 나머지 필터만 적용한다.
     * @param statuses          null·빈 리스트이면 전체 조회. 여러 값이면 그중 하나에 해당하는 공연을 반환한다
     * @param inCalendar        true이면 내 캘린더에 추가한 공연만 반환 (미인증 시 빈 페이지)
     * @param followedOnly      true이면 팔로우한 아티스트의 공연만 반환 (미인증·팔로잉 없으면 빈 페이지)
     * @param ticketOpenPending true이면 티켓 오픈 예정(ticketOpenAt > now) 공연만 반환
     * @param userId            인증 사용자 ID (null이면 isInCalendar 전부 false)
     */
    public PageResponse<ConcertSummaryResponse> getConcerts(String q, List<ConcertStatus> statuses, Boolean inCalendar, Boolean followedOnly,
                                                              Boolean ticketOpenPending, Pageable pageable, Long userId) {
        if (Boolean.TRUE.equals(inCalendar) && userId == null) {
            return emptyPage(pageable);
        }
        Long calendarUserId = Boolean.TRUE.equals(inCalendar) ? userId : null;

        Optional<List<Long>> followedResolution = resolveFollowedArtistIds(userId, Boolean.TRUE.equals(followedOnly));
        if (followedResolution.isPresent() && followedResolution.get().isEmpty()) {
            return emptyPage(pageable);
        }
        List<Long> followedArtistIds = followedResolution.orElse(null);

        List<ConcertStatus> statusFilter = statuses == null || statuses.isEmpty() ? null : statuses;
        boolean pending = Boolean.TRUE.equals(ticketOpenPending);
        LocalDateTime now = LocalDateTime.now();
        // 정렬 값이 같은 공연이 페이지 경계에 걸려도 중복·누락되지 않도록 id를 보조 정렬로 붙인다
        Pageable stablePageable = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), pageable.getSort().and(Sort.by("id")));
        boolean hasQuery = q != null && !q.isBlank();
        Page<Concert> page = hasQuery
                ? concertRepository.searchConcerts(HIDDEN_STATUSES, statusFilter, calendarUserId, followedArtistIds, pending, now, LikeEscapeUtils.containsPattern(q), stablePageable)
                : concertRepository.findConcerts(HIDDEN_STATUSES, statusFilter, calendarUserId, followedArtistIds, pending, now, stablePageable);

        List<ConcertSummaryResponse> content = toConcertSummaryList(page.getContent(), userId);
        return new PageResponse<>(content, page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }

    /**
     * followedOnly 필터에 해당하는 아티스트 ID 목록을 반환한다.
     *
     * @return 필터 미요청 시 {@code Optional.empty()}. 필터 요청 시 팔로우한 아티스트 ID 목록
     *         (미인증·팔로잉 없으면 빈 리스트 — 호출부에서 빈 페이지로 처리해야 함을 의미).
     */
    private Optional<List<Long>> resolveFollowedArtistIds(Long userId, boolean followedOnly) {
        if (!followedOnly) {
            return Optional.empty();
        }
        if (userId == null) {
            return Optional.of(List.of());
        }
        return Optional.of(userFollowArtistRepository.findByUserId(userId).stream()
                .map(UserFollowArtist::getArtistId)
                .toList());
    }

    private PageResponse<ConcertSummaryResponse> emptyPage(Pageable pageable) {
        return new PageResponse<>(List.of(), pageable.getPageNumber(), pageable.getPageSize(), 0L, 0);
    }

    /**
     * 공연 상세 정보를 조회한다. 조회 시 viewCount가 1 증가한다.
     *
     * @param userId 인증된 사용자 ID (null이면 isInCalendar false)
     */
    @Transactional
    public ConcertDetailResponse getConcert(Long id, Long userId) {
        Concert concert = concertRepository.findById(id).orElseThrow(ConcertNotFoundException::new);
        if (concert.getStatus() == EXCLUDED || concert.getStatus() == PENDING) {
            throw new ConcertNotFoundException();
        }
        concertRepository.incrementViewCount(id);

        List<Long> artistIds = concertArtistRepository.findByConcertId(id).stream()
                .map(ConcertArtist::getArtistId)
                .toList();
        Map<Long, String> artistNameMap = buildArtistNameMap(new HashSet<>(artistIds));
        Map<Long, String> koreanNameMap = buildKoreanNameMap(artistIds);
        List<ArtistSummary> artists = artistIds.stream()
                .map(artistId -> new ArtistSummary(artistId, artistNameMap.get(artistId), koreanNameMap.get(artistId)))
                .toList();

        boolean isInCalendar = userId != null &&
                userConcertCalendarRepository.existsByUserIdAndConcertId(userId, id);

        RatingSummary ratingSummary = ratingService
                .getSummaries(RatingTargetType.CONCERT, List.of(id))
                .getOrDefault(id, RatingSummary.empty());

        return new ConcertDetailResponse(
                concert.getId(),
                concert.getPosterUrl(),
                // 공연 상세 이미지 기능 제거(Specification#5). 구버전 앱이 필드를 필수로 읽어 빈 배열로 남긴다
                List.of(),
                artists,
                concert.getTitle(),
                concert.getStartDate(),
                concert.getEndDate(),
                concert.getVenueName(),
                concert.getStatus(),
                concert.getPrice(),
                isInCalendar,
                concert.getTicketOpenAt(),
                buildTicketLinks(id),
                ratingSummary.averageRating(),
                ratingSummary.ratingCount()
        );
    }

    private List<ConcertSummaryResponse> toConcertSummaryList(List<Concert> concerts, Long userId) {
        if (concerts.isEmpty()) {
            return List.of();
        }
        List<Long> concertIds = concerts.stream().map(Concert::getId).toList();
        Map<Long, List<Long>> concertToArtistIds = buildConcertArtistIdsMap(concertIds);
        Set<Long> allArtistIds = concertToArtistIds.values().stream()
                .flatMap(List::stream)
                .collect(Collectors.toSet());
        Map<Long, String> artistNameMap = buildArtistNameMap(allArtistIds);
        Map<Long, String> koreanNameMap = buildKoreanNameMap(List.copyOf(allArtistIds));
        Set<Long> calendarConcertIds = buildCalendarConcertIds(userId, concertIds);
        Map<Long, RatingSummary> ratingSummaryMap =
                ratingService.getSummaries(RatingTargetType.CONCERT, concertIds);
        return concerts.stream().map(concert -> {
            List<ArtistSummary> artists = concertToArtistIds.getOrDefault(concert.getId(), List.of()).stream()
                    .map(artistId -> new ArtistSummary(artistId, artistNameMap.get(artistId), koreanNameMap.get(artistId)))
                    .toList();
            RatingSummary ratingSummary =
                    ratingSummaryMap.getOrDefault(concert.getId(), RatingSummary.empty());
            return new ConcertSummaryResponse(
                    concert.getId(),
                    concert.getPosterUrl(),
                    artists,
                    concert.getTitle(),
                    concert.getStartDate(),
                    concert.getEndDate(),
                    concert.getVenueName(),
                    concert.getStatus(),
                    calendarConcertIds.contains(concert.getId()),
                    concert.getTicketOpenAt(),
                    ratingSummary.averageRating(),
                    ratingSummary.ratingCount()
            );
        }).toList();
    }

    private Set<Long> buildCalendarConcertIds(Long userId, List<Long> concertIds) {
        if (userId == null) {
            return Set.of();
        }
        return userConcertCalendarRepository.findByUserIdAndConcertIdIn(userId, concertIds).stream()
                .map(UserConcertCalendar::getConcertId)
                .collect(Collectors.toSet());
    }

    private List<TicketLinkDto> buildTicketLinks(Long concertId) {
        return concertBookingLinkRepository.findByConcertId(concertId).stream()
                .map(link -> new TicketLinkDto(link.getId(), link.getName(), link.getUrl()))
                .toList();
    }


    private Map<Long, List<Long>> buildConcertArtistIdsMap(List<Long> concertIds) {
        if (concertIds.isEmpty()) {
            return Map.of();
        }
        return concertArtistRepository.findByConcertIdIn(concertIds).stream()
                .collect(Collectors.groupingBy(
                        ConcertArtist::getConcertId,
                        Collectors.mapping(ConcertArtist::getArtistId, Collectors.toList())
                ));
    }

    private Map<Long, String> buildArtistNameMap(Set<Long> artistIds) {
        if (artistIds.isEmpty()) {
            return Map.of();
        }
        return artistRepository.findAllById(artistIds).stream()
                .collect(Collectors.toMap(Artist::getId, Artist::getName));
    }

    private Map<Long, String> buildKoreanNameMap(List<Long> artistIds) {
        if (artistIds.isEmpty()) {
            return Map.of();
        }
        return artistAliasRepository.findByArtistIdInAndLocale(artistIds, "ko").stream()
                .sorted(Comparator.comparingLong(ArtistAlias::getId))
                .collect(Collectors.toMap(ArtistAlias::getArtistId, ArtistAlias::getName, (existing, replacement) -> existing));
    }
}
