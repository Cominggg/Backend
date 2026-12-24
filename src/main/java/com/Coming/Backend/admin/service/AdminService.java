package com.Coming.Backend.admin.service;

import com.Coming.Backend.admin.client.DataPipelineClient;
import com.Coming.Backend.admin.dto.AdminArtistCollectRequest;
import com.Coming.Backend.admin.dto.AdminArtistDetailResponse;
import com.Coming.Backend.admin.dto.AdminArtistUpdateRequest;
import com.Coming.Backend.admin.dto.AdminConcertCollectRequest;
import com.Coming.Backend.admin.dto.AdminConcertCreateRequest;
import com.Coming.Backend.admin.dto.AdminConcertCreateResponse;
import com.Coming.Backend.admin.dto.AdminUserListItemResponse;
import com.Coming.Backend.admin.dto.AdminUserSuspendRequest;
import com.Coming.Backend.admin.dto.BookingLinkRequest;
import com.Coming.Backend.admin.dto.DataArtistSearchResult;
import com.Coming.Backend.admin.dto.DataConcertSearchResult;
import com.Coming.Backend.admin.dto.PipelineArtistCollectResult;
import com.Coming.Backend.admin.dto.PipelineConcertCollectResult;
import com.Coming.Backend.admin.dto.PipelineSetlistCollectResult;
import com.Coming.Backend.admin.dto.AdminCandidateArtistResponse;
import com.Coming.Backend.admin.dto.AdminConcertDetailResponse;
import com.Coming.Backend.admin.dto.AdminConcertStateUpdateRequest;
import com.Coming.Backend.admin.dto.AdminArtistSearchResult;
import com.Coming.Backend.admin.dto.AdminExcludedArtistResponse;
import com.Coming.Backend.admin.dto.AdminExcludedConcertResponse;
import com.Coming.Backend.admin.dto.AdminConcertApproveRequest;
import com.Coming.Backend.admin.dto.AdminConcertUpdateRequest;
import com.Coming.Backend.admin.dto.AdminInquiryDetailResponse;
import com.Coming.Backend.admin.dto.AdminInquiryListItemResponse;
import com.Coming.Backend.admin.dto.AdminInquiryStatusUpdateRequest;
import com.Coming.Backend.admin.dto.AdminNoticeCreateRequest;
import com.Coming.Backend.admin.dto.AdminNoticeCreateResponse;
import com.Coming.Backend.admin.dto.AdminNoticeDetailResponse;
import com.Coming.Backend.admin.dto.AdminNoticeListItemResponse;
import com.Coming.Backend.admin.dto.AdminNoticeUpdateRequest;
import com.Coming.Backend.admin.dto.AdminPendingConcertResponse;
import com.Coming.Backend.admin.dto.AdminReportDetailResponse;
import com.Coming.Backend.admin.dto.AdminReportListItemResponse;
import com.Coming.Backend.admin.dto.AdminReportStatusUpdateRequest;
import com.Coming.Backend.admin.exception.BotAccountProtectedException;
import com.Coming.Backend.admin.exception.PipelineConflictException;
import com.Coming.Backend.admin.repository.ArtistCollectLockRepository;
import com.Coming.Backend.artist.entity.Artist;
import com.Coming.Backend.artist.entity.ArtistAlias;
import com.Coming.Backend.artist.entity.ArtistUrl;
import com.Coming.Backend.auth.entity.UserStatus;
import com.Coming.Backend.auth.bot.BotApiKeyAuthenticationFilter;
import com.Coming.Backend.auth.exception.UserNotFoundException;
import com.Coming.Backend.auth.service.ProfileImageService;
import com.Coming.Backend.auth.service.SuspensionService;
import com.Coming.Backend.auth.service.WithdrawalService;
import com.Coming.Backend.common.util.LikeEscapeUtils;
import com.Coming.Backend.common.util.TiptapContentCodec;
import com.Coming.Backend.common.util.TiptapContentCodec.SanitizedContent;
import com.Coming.Backend.concert.dto.ArtistSummary;
import com.Coming.Backend.artist.exception.ArtistNotFoundException;
import com.Coming.Backend.artist.repository.ArtistAliasRepository;
import com.Coming.Backend.artist.repository.ArtistRepository;
import com.Coming.Backend.artist.repository.ArtistUrlRepository;
import com.Coming.Backend.common.exception.ContentImageInvalidException;
import com.Coming.Backend.common.exception.InvalidInputException;
import com.Coming.Backend.auth.entity.User;
import com.Coming.Backend.auth.repository.UserRepository;
import com.Coming.Backend.common.response.PageResponse;
import com.Coming.Backend.concert.entity.Concert;
import com.Coming.Backend.concert.entity.ConcertArtist;
import com.Coming.Backend.concert.entity.ConcertArtistCandidate;
import com.Coming.Backend.concert.entity.ConcertBookingLink;
import com.Coming.Backend.concert.entity.ConcertStatus;
import com.Coming.Backend.concert.exception.ConcertAlreadyExistsException;
import com.Coming.Backend.concert.exception.ConcertArtistAlreadyExistsException;
import com.Coming.Backend.concert.exception.ConcertArtistNotFoundException;
import com.Coming.Backend.concert.exception.ConcertIsPendingException;
import com.Coming.Backend.concert.exception.ConcertNotFoundException;
import com.Coming.Backend.concert.exception.ConcertPosterInvalidException;
import com.Coming.Backend.concert.exception.ConcertNotPendingException;
import com.Coming.Backend.concert.repository.ConcertArtistCandidateRepository;
import com.Coming.Backend.concert.repository.ConcertArtistRepository;
import com.Coming.Backend.concert.repository.ConcertBookingLinkRepository;
import com.Coming.Backend.concert.repository.ConcertRepository;
import com.Coming.Backend.inquiry.entity.Inquiry;
import com.Coming.Backend.inquiry.entity.InquiryStatus;
import com.Coming.Backend.inquiry.entity.InquiryType;
import com.Coming.Backend.inquiry.exception.InquiryNotFoundException;
import com.Coming.Backend.inquiry.exception.InvalidInquiryStatusException;
import com.Coming.Backend.inquiry.repository.InquiryRepository;
import com.Coming.Backend.notice.entity.Notice;
import com.Coming.Backend.notice.exception.NoticeNotFoundException;
import com.Coming.Backend.notice.repository.NoticeRepository;
import com.Coming.Backend.upload.entity.ImageUploadTargetType;
import com.Coming.Backend.upload.entity.UploadPurpose;
import com.Coming.Backend.upload.service.ImageUploadAttachmentService;
import com.Coming.Backend.upload.service.ImageUploadAttachmentService.AttachmentPlan;
import com.Coming.Backend.post.entity.Comment;
import com.Coming.Backend.post.entity.Post;
import com.Coming.Backend.post.repository.CommentRepository;
import com.Coming.Backend.post.repository.PostRepository;
import com.Coming.Backend.post.service.CommentService;
import com.Coming.Backend.post.service.PostService;
import com.Coming.Backend.report.entity.Report;
import com.Coming.Backend.report.entity.ReportStatus;
import com.Coming.Backend.report.entity.ReportTargetType;
import com.Coming.Backend.report.exception.ReportNotFoundException;
import com.Coming.Backend.report.exception.ReportTargetNotFoundException;
import com.Coming.Backend.report.repository.ReportRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminService {

    /** 공연 포스터 객체 키 접두어. 기록 없는 Data 포스터를 직접 지울 때 이 아래만 지운다. */
    private static final String POSTER_KEY_PREFIX = "concerts/posters/";

    private final ArtistRepository artistRepository;
    private final ArtistAliasRepository artistAliasRepository;
    private final ArtistUrlRepository artistUrlRepository;
    private final InquiryRepository inquiryRepository;
    private final NoticeRepository noticeRepository;
    private final ReportRepository reportRepository;
    private final PostService postService;
    private final CommentService commentService;
    private final UserRepository userRepository;
    private final PostRepository postRepository;
    private final CommentRepository commentRepository;
    private final SuspensionService suspensionService;
    private final WithdrawalService withdrawalService;
    private final ConcertRepository concertRepository;
    private final ConcertArtistRepository concertArtistRepository;
    private final ConcertArtistCandidateRepository concertArtistCandidateRepository;
    private final ConcertBookingLinkRepository concertBookingLinkRepository;
    private final DataPipelineClient dataPipelineClient;
    private final ArtistCollectLockRepository artistCollectLockRepository;
    private final ImageUploadAttachmentService imageUploadAttachmentService;
    private final ProfileImageService profileImageService;

    /**
     * 어드민 아티스트 단건을 조회한다. 존재하지 않는 아티스트 ID이면 ArtistNotFoundException을 던진다.
     */
    public AdminArtistDetailResponse getAdminArtist(Long id) {
        Artist artist = artistRepository.findById(id)
                .orElseThrow(ArtistNotFoundException::new);
        return AdminArtistDetailResponse.of(artist, artistAliasRepository.findByArtistId(id),
                artistUrlRepository.findByArtistId(id));
    }

    /**
     * 아티스트 정보를 수정한다. aliases가 전달된 경우 기존 alias와 diff를 계산해 추가·삭제하고, links가 전달된 경우 기존 링크를 전체 교체한다.
     * imageUrl은 빈 문자열이면 삭제, null이면 무변경으로 처리한다. 존재하지 않는 아티스트 ID이면 ArtistNotFoundException을 던진다.
     */
    @Transactional
    public void updateArtist(Long id, AdminArtistUpdateRequest request) {
        Artist artist = artistRepository.findById(id)
                .orElseThrow(ArtistNotFoundException::new);
        artist.update(request.name(), request.sortName());

        if (request.imageUrl() != null) {
            artist.updateImageUrl(request.imageUrl().isBlank() ? null : request.imageUrl());
        }

        if (request.aliases() != null) {
            applyAliasesDiff(id, request.aliases());
        }

        if (request.links() != null) {
            replaceLinks(id, request.links());
        }
    }

    private void replaceLinks(Long artistId, List<AdminArtistUpdateRequest.LinkRequest> links) {
        Set<String> types = links.stream()
                .map(AdminArtistUpdateRequest.LinkRequest::type)
                .collect(Collectors.toSet());
        if (types.size() != links.size()) {
            throw new InvalidInputException();
        }

        artistUrlRepository.deleteByArtistId(artistId);
        if (links.isEmpty()) {
            return;
        }
        List<ArtistUrl> entities = links.stream()
                .map(link -> ArtistUrl.builder().artistId(artistId).type(link.type()).url(link.url()).build())
                .toList();
        artistUrlRepository.saveAll(entities);
    }

    private void applyAliasesDiff(Long artistId, AdminArtistUpdateRequest.AliasesRequest aliases) {
        Map<String, List<ArtistAlias>> existingByLocale = artistAliasRepository.findByArtistId(artistId)
                .stream()
                .filter(a -> a.getLocale() != null)
                .collect(Collectors.groupingBy(ArtistAlias::getLocale));

        List<ArtistAlias> toDelete = new ArrayList<>();
        List<ArtistAlias> toInsert = new ArrayList<>();

        collectLocaleDiff(artistId, "ja", aliases.ja(), existingByLocale.getOrDefault("ja", List.of()), toDelete, toInsert);
        collectLocaleDiff(artistId, "en", aliases.en(), existingByLocale.getOrDefault("en", List.of()), toDelete, toInsert);
        collectLocaleDiff(artistId, "ko", aliases.ko(), existingByLocale.getOrDefault("ko", List.of()), toDelete, toInsert);

        if (!toDelete.isEmpty()) artistAliasRepository.deleteAll(toDelete);
        if (!toInsert.isEmpty()) artistAliasRepository.saveAll(toInsert);
    }

    private void collectLocaleDiff(Long artistId, String locale, List<String> requested,
            List<ArtistAlias> existing, List<ArtistAlias> toDelete, List<ArtistAlias> toInsert) {
        if (requested == null) return;

        Set<String> requestedNames = requested.stream()
                .filter(n -> n != null && !n.isBlank())
                .collect(Collectors.toSet());
        Set<String> existingNames = existing.stream()
                .map(ArtistAlias::getName)
                .collect(Collectors.toSet());

        existing.stream()
                .filter(a -> !requestedNames.contains(a.getName()))
                .forEach(toDelete::add);

        requestedNames.stream()
                .filter(name -> !existingNames.contains(name))
                .map(name -> ArtistAlias.builder().artistId(artistId).name(name).locale(locale).build())
                .forEach(toInsert::add);
    }

    /**
     * 전체 문의 목록을 조회한다. type·status 중 null인 항목은 필터 없이 조회한다.
     */
    public PageResponse<AdminInquiryListItemResponse> getInquiries(InquiryType type, InquiryStatus status, Pageable pageable) {
        Page<Inquiry> page;
        if (type != null && status != null) {
            page = inquiryRepository.findAllByTypeAndStatus(type, status, pageable);
        } else if (type != null) {
            page = inquiryRepository.findAllByType(type, pageable);
        } else if (status != null) {
            page = inquiryRepository.findAllByStatus(status, pageable);
        } else {
            page = inquiryRepository.findAll(pageable);
        }

        List<Long> userIds = page.getContent().stream()
                .map(Inquiry::getUserId)
                .distinct()
                .toList();
        // 탈퇴 회원은 닉네임이 null이라 toMap에 넣을 수 없으므로 제외한다(getOrDefault로 빈 문자열 노출).
        Map<Long, String> nicknameByUserId = userRepository.findAllByIdIn(userIds).stream()
                .filter(user -> user.getNickname() != null)
                .collect(Collectors.toMap(User::getId, User::getNickname));

        return PageResponse.from(page.map(inquiry ->
                AdminInquiryListItemResponse.of(inquiry, nicknameByUserId.getOrDefault(inquiry.getUserId(), ""))));
    }

    /**
     * 문의 상세를 조회한다. 존재하지 않는 ID이면 InquiryNotFoundException을 던진다.
     */
    public AdminInquiryDetailResponse getInquiryDetail(Long id) {
        Inquiry inquiry = inquiryRepository.findById(id)
                .orElseThrow(InquiryNotFoundException::new);
        String nickname = userRepository.findById(inquiry.getUserId())
                .map(User::getNickname)
                .orElse("");
        return AdminInquiryDetailResponse.of(inquiry, nickname);
    }

    /**
     * 문의 처리 상태를 변경한다. 존재하지 않는 ID이면 InquiryNotFoundException을 던진다.
     */
    @Transactional
    public void updateInquiryStatus(Long id, AdminInquiryStatusUpdateRequest request) {
        if (request.status() == InquiryStatus.PENDING) {
            throw new InvalidInquiryStatusException();
        }
        Inquiry inquiry = inquiryRepository.findById(id)
                .orElseThrow(InquiryNotFoundException::new);
        inquiry.updateStatus(request.status(), request.adminNote());
    }

    /**
     * 전체 공지사항 목록을 활성 여부 무관하게 조회한다.
     */
    public PageResponse<AdminNoticeListItemResponse> getNotices(Pageable pageable) {
        return PageResponse.from(noticeRepository.findAll(pageable).map(AdminNoticeListItemResponse::of));
    }

    /**
     * 공지사항 상세를 활성 여부 무관하게 조회한다. 존재하지 않는 ID이면 NoticeNotFoundException을 던진다.
     */
    public AdminNoticeDetailResponse getAdminNotice(Long id) {
        Notice notice = noticeRepository.findById(id).orElseThrow(NoticeNotFoundException::new);
        return AdminNoticeDetailResponse.of(notice);
    }

    /**
     * 공지사항을 작성한다. active를 지정하지 않으면 기본 활성 상태로 등록한다.
     * 본문은 게시글과 같은 공통 스키마·길이 제한으로 검증하고 허용 밖 attrs는 지워 저장한다.
     * 본문 사진은 저장하는 관리자 본인이 올린 NOTICE 업로드여야 하고(아니면 ContentImageInvalidException), 이 공지에 연결된다.
     */
    @Transactional
    public AdminNoticeCreateResponse createNotice(Long adminId, AdminNoticeCreateRequest request) {
        SanitizedContent content = TiptapContentCodec.sanitize(request.content());
        AttachmentPlan imagePlan = planNoticeImages(null, adminId, content);
        Notice notice = Notice.builder()
                .userId(adminId)
                .title(request.title())
                .content(content.json())
                .active(request.active() == null || request.active())
                .build();
        noticeRepository.save(notice);
        imageUploadAttachmentService.apply(imagePlan, notice.getId());
        return new AdminNoticeCreateResponse(notice.getId());
    }

    /**
     * 공지사항을 수정한다. title·content·active 중 null인 항목은 변경하지 않는다.
     * content가 주어지면 작성과 같은 방식으로 검증한다. 이미 이 공지에 연결된 사진은 올린 관리자와 관계없이 통과하고,
     * 새로 넣은 사진은 이 공지에 연결하며, 본문에서 빠진 사진은 커밋 직후 삭제한다. 동시 수정·삭제와 겹치지 않도록 행을 잠근다.
     * 존재하지 않는 ID이면 NoticeNotFoundException을 던진다.
     */
    @Transactional
    public void updateNotice(Long adminId, Long id, AdminNoticeUpdateRequest request) {
        Notice notice = noticeRepository.findByIdForUpdate(id).orElseThrow(NoticeNotFoundException::new);
        String contentJson = null;
        if (request.content() != null) {
            SanitizedContent content = TiptapContentCodec.sanitize(request.content());
            contentJson = content.json();
            imageUploadAttachmentService.apply(planNoticeImages(id, adminId, content), id);
        }
        notice.update(request.title(), contentJson);
        if (request.active() != null) {
            if (request.active()) {
                notice.activate();
            } else {
                notice.deactivate();
            }
        }
    }

    /**
     * 공지사항을 삭제한다. 본문 사진은 커밋 직후 삭제한다. 존재하지 않는 ID이면 NoticeNotFoundException을 던진다.
     */
    @Transactional
    public void deleteNotice(Long id) {
        Notice notice = noticeRepository.findByIdForUpdate(id).orElseThrow(NoticeNotFoundException::new);
        imageUploadAttachmentService.releaseAll(ImageUploadTargetType.NOTICE, id);
        noticeRepository.delete(notice);
    }

    private AttachmentPlan planNoticeImages(Long noticeId, Long adminId, SanitizedContent content) {
        return imageUploadAttachmentService.plan(ImageUploadTargetType.NOTICE, noticeId, content.imageSources(),
                UploadPurpose.NOTICE, adminId, ContentImageInvalidException::new);
    }

    /**
     * 전체 신고 목록을 조회한다. targetType·status 중 null인 항목은 필터 없이 조회한다.
     */
    public PageResponse<AdminReportListItemResponse> getReports(ReportTargetType targetType, ReportStatus status, Pageable pageable) {
        Page<Report> page;
        if (targetType != null && status != null) {
            page = reportRepository.findAllByTargetTypeAndStatus(targetType, status, pageable);
        } else if (targetType != null) {
            page = reportRepository.findAllByTargetType(targetType, pageable);
        } else if (status != null) {
            page = reportRepository.findAllByStatus(status, pageable);
        } else {
            page = reportRepository.findAll(pageable);
        }

        List<Long> reporterIds = page.getContent().stream()
                .map(Report::getReporterId)
                .distinct()
                .toList();
        // 탈퇴 회원은 닉네임이 null이라 toMap에 넣을 수 없으므로 제외한다(getOrDefault로 빈 문자열 노출).
        Map<Long, String> nicknameByUserId = userRepository.findAllByIdIn(reporterIds).stream()
                .filter(user -> user.getNickname() != null)
                .collect(Collectors.toMap(User::getId, User::getNickname));

        return PageResponse.from(page.map(report ->
                AdminReportListItemResponse.of(report, nicknameByUserId.getOrDefault(report.getReporterId(), ""))));
    }

    /**
     * 신고 상세를 조회한다. 존재하지 않는 ID이면 ReportNotFoundException을 던진다.
     */
    public AdminReportDetailResponse getReportDetail(Long id) {
        Report report = reportRepository.findById(id).orElseThrow(ReportNotFoundException::new);
        String nickname = userRepository.findById(report.getReporterId())
                .map(User::getNickname)
                .orElse("");
        User targetAuthor = findTargetAuthorId(report).flatMap(userRepository::findById).orElse(null);
        return AdminReportDetailResponse.of(report, nickname, targetAuthor);
    }

    /**
     * 신고 처리 상태를 변경한다. suspend가 있으면 신고 대상 작성자를 정지하고, deleteTarget이 true이면
     * 신고 대상 게시글·댓글을 함께 강제 삭제한다. 모두 한 트랜잭션으로 처리한다.
     * 존재하지 않는 ID이면 ReportNotFoundException, 정지할 작성자를 찾을 수 없으면 ReportTargetNotFoundException을 던진다.
     */
    @Transactional
    public void updateReportStatus(Long id, AdminReportStatusUpdateRequest request) {
        Report report = reportRepository.findById(id).orElseThrow(ReportNotFoundException::new);
        report.updateStatus(request.status(), request.adminNote());
        // 게시글은 물리 삭제되어 작성자를 알 수 없게 되므로 삭제보다 먼저 정지한다.
        if (request.suspend() != null) {
            Long authorId = findTargetAuthorId(report).orElseThrow(ReportTargetNotFoundException::new);
            suspensionService.suspend(authorId, request.suspend().toCommand());
        }
        if (Boolean.TRUE.equals(request.deleteTarget())) {
            if (report.getTargetType() == ReportTargetType.POST) {
                postService.adminDelete(report.getTargetId());
            } else {
                commentService.adminDelete(report.getTargetId());
            }
        }
    }

    private Optional<Long> findTargetAuthorId(Report report) {
        if (report.getTargetType() == ReportTargetType.POST) {
            return postRepository.findById(report.getTargetId()).map(Post::getUserId);
        }
        return commentRepository.findById(report.getTargetId()).map(Comment::getUserId);
    }

    /**
     * 탈퇴하지 않은 회원을 이메일·닉네임으로 검색한다. keyword가 비어 있으면 전체 회원을 조회한다.
     */
    public PageResponse<AdminUserListItemResponse> searchUsers(String keyword, Pageable pageable) {
        List<UserStatus> notWithdrawn = List.of(UserStatus.ACTIVE, UserStatus.SUSPENDED);
        Page<User> page = keyword == null || keyword.isBlank()
                ? userRepository.findByStatusIn(notWithdrawn, pageable)
                : userRepository.searchByEmailOrNickname(LikeEscapeUtils.escape(keyword.strip()), notWithdrawn, pageable);
        return PageResponse.from(page.map(AdminUserListItemResponse::from));
    }

    /**
     * 회원을 정지한다. 정지 처리 내용은 SuspensionService 참고.
     *
     * @throws InvalidInputException 지원하지 않는 정지 일수인 경우
     */
    @Transactional
    public void suspendUser(Long userId, AdminUserSuspendRequest request) {
        suspensionService.suspend(userId, request.toCommand());
    }

    /**
     * 회원 정지를 해제한다.
     */
    @Transactional
    public void unsuspendUser(Long userId) {
        suspensionService.unsuspend(userId);
    }

    /**
     * 이용약관을 어긴 프로필 사진(신고·권리자 요청)을 지운다. 사진이 없어도 성공하고, 지운 사진은 커밋 직후 삭제한다.
     *
     * @throws UserNotFoundException 존재하지 않거나 탈퇴한 회원인 경우
     */
    @Transactional
    public void deleteUserProfileImage(Long userId) {
        // 본인 변경·탈퇴와 겹치지 않도록 회원 행을 잠근다
        User user = userRepository.findByIdForUpdate(userId)
                .filter(found -> found.getStatus() != UserStatus.INACTIVE)
                .orElseThrow(UserNotFoundException::new);
        profileImageService.remove(user);
    }

    /**
     * 로그인할 수 없는 정지 회원의 이메일 요청 등으로 관리자가 대신 탈퇴 처리한다. 본인 탈퇴와 같은 로직을 쓴다.
     * 수집 봇 계정은 탈퇴하면 봇 인증이 영구히 꺼지므로 거부한다.
     *
     * @throws BotAccountProtectedException 대상이 수집 봇 계정(provider=service)
     */
    @Transactional
    public void withdrawUser(Long userId) {
        userRepository.findById(userId)
                .filter(u -> BotApiKeyAuthenticationFilter.BOT_PROVIDER.equals(u.getProvider()))
                .ifPresent(u -> { throw new BotAccountProtectedException(); });
        withdrawalService.withdraw(userId);
    }

    /**
     * status 제한 없이 공연 단건을 조회한다. EXCLUDED 포함 모든 상태 조회 가능.
     *
     * @throws ConcertNotFoundException 존재하지 않는 공연 ID
     */
    public AdminConcertDetailResponse getAdminConcert(Long id) {
        Concert concert = concertRepository.findById(id)
                .orElseThrow(ConcertNotFoundException::new);
        List<Long> artistIds = concertArtistRepository.findByConcertId(id).stream()
                .map(ConcertArtist::getArtistId)
                .toList();
        Map<Long, String> koreanNameMap = buildKoreanNameMap(artistIds);
        List<ArtistSummary> artists = artistRepository.findAllById(artistIds).stream()
                .map(a -> new ArtistSummary(a.getId(), a.getName(), koreanNameMap.get(a.getId())))
                .toList();
        // imageUrls는 deprecated: 공연 상세 이미지 기능 제거(Specification#5)로 항상 빈 배열
        return AdminConcertDetailResponse.of(concert, concertBookingLinkRepository.findByConcertId(id), artists,
                List.of());
    }

    /**
     * 공연 정보를 수정한다. bookingLinks가 있으면 기존 목록을 삭제 후 새로 저장한다. imageUrls는 무시한다(deprecated).
     * 포스터는 {@link #changePoster} 규칙을 따른다. 존재하지 않는 ID이면 ConcertNotFoundException을 던진다.
     *
     * @throws ConcertPosterInvalidException posterUrl이 쓸 수 없는 값인 경우
     */
    @Transactional
    public void updateConcert(Long adminId, Long id, AdminConcertUpdateRequest request) {
        Concert concert = concertRepository.findById(id)
                .orElseThrow(ConcertNotFoundException::new);
        changePoster(adminId, concert, request.posterUrl());
        concert.update(request.title(), request.cast(), request.startDate(), request.endDate(),
                request.venueName(), null, request.price(), request.ticketOpenAt());

        if (request.bookingLinks() != null) {
            replaceBookingLinks(id, request.bookingLinks());
        }
    }

    /**
     * 어드민이 공연을 직접 등록한다. KOPIS 연동 없이 저장되며, 초기 상태는 날짜 기준으로 계산된다.
     * posterUrl은 요청한 관리자 본인의 CONCERT_POSTER 업로드 URL만 받고 이 공연에 연결한다. 생략·null·""이면 포스터 없음.
     * imageUrls는 무시한다(deprecated).
     *
     * @throws ConcertAlreadyExistsException title·startDate·endDate가 모두 일치하는 공연이 이미 존재하는 경우
     * @throws ConcertPosterInvalidException posterUrl이 쓸 수 없는 값인 경우
     */
    @Transactional
    public AdminConcertCreateResponse createConcert(Long adminId, AdminConcertCreateRequest request) {
        boolean isDuplicate = concertRepository.existsByTitleAndStartDateAndEndDate(
                request.title(), request.startDate(), request.endDate());
        if (isDuplicate) {
            throw new ConcertAlreadyExistsException();
        }
        boolean hasPoster = request.posterUrl() != null && !request.posterUrl().isEmpty();
        AttachmentPlan posterPlan = hasPoster ? planPoster(adminId, null, List.of(request.posterUrl())) : null;

        ConcertStatus status = computeStatusFromDates(request.startDate(), request.endDate());
        Concert concert = Concert.builder()
                .title(request.title())
                .cast(request.cast())
                .startDate(request.startDate())
                .endDate(request.endDate())
                .venueName(request.venueName())
                .posterUrl(hasPoster ? request.posterUrl() : null)
                .price(request.price())
                .status(status)
                .viewCount(0L)
                .kopisUpdateDate(LocalDate.now())
                .ticketOpenAt(request.ticketOpenAt())
                .createdBy(adminId)
                .build();
        Concert saved = concertRepository.save(concert);
        if (posterPlan != null) {
            imageUploadAttachmentService.apply(posterPlan, saved.getId());
        }

        if (request.bookingLinks() != null) {
            replaceBookingLinks(saved.getId(), request.bookingLinks());
        }
        return new AdminConcertCreateResponse(saved.getId());
    }

    /**
     * 포스터 URL 규칙(admin.md)대로 포스터를 바꾼다. null이거나 현재 값과 같으면 그대로 두고, ""이면 지우며,
     * 그 밖에는 요청한 관리자 본인의 CONCERT_POSTER 업로드여야 한다. 이전 포스터는 커밋 직후 지운다:
     * 업로드 기록이 있으면 업로드 해제로, 기록 없이 Data가 옮긴 R2 객체(concerts/posters/...)면 객체를 직접 지운다.
     * 외부 URL(KOPIS·예매처)은 지울 객체가 없다.
     */
    private void changePoster(Long adminId, Concert concert, String posterUrl) {
        String previousUrl = concert.getPosterUrl();
        if (posterUrl == null || posterUrl.equals(previousUrl)) {
            return;
        }
        List<String> urls = posterUrl.isEmpty() ? List.of() : List.of(posterUrl);
        imageUploadAttachmentService.apply(planPoster(adminId, concert.getId(), urls), concert.getId());
        if (previousUrl != null) {
            imageUploadAttachmentService.releaseUnrecorded(previousUrl, POSTER_KEY_PREFIX);
        }
        concert.changePoster(posterUrl.isEmpty() ? null : posterUrl);
    }

    private AttachmentPlan planPoster(Long adminId, Long concertId, List<String> urls) {
        return imageUploadAttachmentService.plan(ImageUploadTargetType.CONCERT_POSTER, concertId, urls,
                UploadPurpose.CONCERT_POSTER, adminId, ConcertPosterInvalidException::new);
    }

    private void replaceBookingLinks(Long concertId, List<BookingLinkRequest> bookingLinks) {
        concertBookingLinkRepository.deleteByConcertId(concertId);
        List<ConcertBookingLink> links = bookingLinks.stream()
                .map(link -> ConcertBookingLink.builder()
                        .concertId(concertId)
                        .name(link.name())
                        .url(link.url())
                        .build())
                .toList();
        concertBookingLinkRepository.saveAll(links);
    }


    /**
     * 공연 상태를 강제 변경한다. 이전 또는 새 상태가 UPCOMING·ONGOING이면 연결된 아티스트의 is_coming을 재계산한다.
     *
     * @throws ConcertNotFoundException 존재하지 않는 공연 ID
     */
    @Transactional
    public void forceChangeConcertState(Long id, AdminConcertStateUpdateRequest request) {
        Concert concert = concertRepository.findById(id)
                .orElseThrow(ConcertNotFoundException::new);
        ConcertStatus previousStatus = concert.forceChangeStatus(request.status());

        List<ConcertStatus> activeStatuses = List.of(ConcertStatus.UPCOMING, ConcertStatus.ONGOING);
        if (activeStatuses.contains(previousStatus) || activeStatuses.contains(request.status())) {
            List<Long> artistIds = concertArtistRepository.findByConcertId(id).stream()
                    .map(ConcertArtist::getArtistId)
                    .distinct()
                    .toList();
            artistRepository.findAllById(artistIds).forEach(artist ->
                    artist.updateIsComing(concertRepository.existsActiveByArtistId(artist.getId(), activeStatuses)));
        }
    }

    /**
     * EXCLUDED 상태 공연 목록과 각 공연에 연결된 아티스트를 반환한다.
     */
    @Transactional(readOnly = true)
    public PageResponse<AdminExcludedConcertResponse> getExcludedConcerts(Pageable pageable) {
        Page<Concert> page = concertRepository.findByStatus(ConcertStatus.EXCLUDED, pageable);

        List<Long> concertIds = page.getContent().stream().map(Concert::getId).toList();
        Map<Long, List<ConcertArtist>> artistsByConcertId = concertArtistRepository
                .findByConcertIdIn(concertIds).stream()
                .collect(Collectors.groupingBy(ConcertArtist::getConcertId));

        List<Long> artistIds = artistsByConcertId.values().stream()
                .flatMap(List::stream)
                .map(ConcertArtist::getArtistId)
                .distinct()
                .toList();
        Map<Long, String> artistNameById = artistRepository.findAllById(artistIds).stream()
                .collect(Collectors.toMap(Artist::getId, Artist::getName));
        Map<Long, String> koreanNameMap = buildKoreanNameMap(artistIds);

        List<AdminExcludedConcertResponse> content = page.getContent().stream()
                .map(concert -> {
                    List<AdminExcludedArtistResponse> artists = artistsByConcertId
                            .getOrDefault(concert.getId(), List.of()).stream()
                            .map(ca -> new AdminExcludedArtistResponse(
                                    ca.getArtistId(),
                                    artistNameById.get(ca.getArtistId()),
                                    koreanNameMap.get(ca.getArtistId())))
                            .toList();
                    return AdminExcludedConcertResponse.of(concert, artists);
                })
                .toList();

        return new PageResponse<>(content, page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }

    /**
     * PENDING 상태 공연 목록과 각 공연의 후보 아티스트를 반환한다.
     */
    @Transactional(readOnly = true)
    public PageResponse<AdminPendingConcertResponse> getPendingConcerts(Pageable pageable) {
        Page<Concert> page = concertRepository.findByStatus(ConcertStatus.PENDING, pageable);

        List<Long> concertIds = page.getContent().stream().map(Concert::getId).toList();
        Map<Long, List<ConcertArtistCandidate>> candidatesByConcertId = concertArtistCandidateRepository
                .findByConcertIdIn(concertIds).stream()
                .collect(Collectors.groupingBy(ConcertArtistCandidate::getConcertId));

        List<Long> artistIds = candidatesByConcertId.values().stream()
                .flatMap(List::stream)
                .map(ConcertArtistCandidate::getArtistId)
                .distinct()
                .toList();
        Map<Long, String> artistNameById = artistRepository.findAllById(artistIds).stream()
                .collect(Collectors.toMap(Artist::getId, Artist::getName));
        Map<Long, String> koreanNameMap = buildKoreanNameMap(artistIds);

        Map<Long, List<ConcertBookingLink>> linksByConcertId = concertBookingLinkRepository
                .findByConcertIdIn(concertIds).stream()
                .collect(Collectors.groupingBy(ConcertBookingLink::getConcertId));

        List<AdminPendingConcertResponse> content = page.getContent().stream()
                .map(concert -> {
                    List<AdminCandidateArtistResponse> candidates = candidatesByConcertId
                            .getOrDefault(concert.getId(), List.of()).stream()
                            .map(c -> new AdminCandidateArtistResponse(
                                    c.getArtistId(),
                                    artistNameById.get(c.getArtistId()),
                                    koreanNameMap.get(c.getArtistId())))
                            .toList();
                    List<ConcertBookingLink> links = linksByConcertId.getOrDefault(concert.getId(), List.of());
                    return AdminPendingConcertResponse.of(concert, links, candidates);
                })
                .toList();

        return new PageResponse<>(content, page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }

    /**
     * PENDING 공연을 승인한다. 후보 아티스트를 concert_artist로 이동하고, 날짜 기반으로 상태를 계산하며, 연결된 아티스트의 is_coming을 갱신한다.
     * request가 제공된 경우 ticketOpenAt과 bookingLinks를 함께 저장한다.
     *
     * @param request 티켓 오픈 일시·예매 링크 (선택, null 가능)
     * @throws ConcertNotFoundException   존재하지 않는 공연 ID
     * @throws ConcertNotPendingException 공연이 PENDING 상태가 아닌 경우
     */
    @Transactional
    public void approveConcert(Long concertId, AdminConcertApproveRequest request) {
        Concert concert = concertRepository.findById(concertId)
                .orElseThrow(ConcertNotFoundException::new);
        if (concert.getStatus() != ConcertStatus.PENDING) {
            throw new ConcertNotPendingException();
        }

        List<ConcertArtistCandidate> candidates = concertArtistCandidateRepository.findByConcertId(concertId);

        List<ConcertArtist> mappings = candidates.stream()
                .map(c -> ConcertArtist.builder()
                        .concertId(c.getConcertId())
                        .artistId(c.getArtistId())
                        .build())
                .toList();
        concertArtistRepository.saveAll(mappings);
        concertArtistCandidateRepository.deleteByConcertId(concertId);

        ConcertStatus computedStatus = computeStatusFromDates(concert.getStartDate(), concert.getEndDate());
        concert.forceChangeStatus(computedStatus);

        List<Long> artistIds = candidates.stream().map(ConcertArtistCandidate::getArtistId).distinct().toList();
        List<ConcertStatus> activeStatuses = List.of(ConcertStatus.UPCOMING, ConcertStatus.ONGOING);
        artistRepository.findAllById(artistIds).forEach(artist ->
                artist.updateIsComing(concertRepository.existsActiveByArtistId(artist.getId(), activeStatuses)));

        if (request != null) {
            if (request.ticketOpenAt() != null) {
                concert.update(null, null, null, null, null, null, null, request.ticketOpenAt());
            }
            if (request.bookingLinks() != null && !request.bookingLinks().isEmpty()) {
                concertBookingLinkRepository.deleteByConcertId(concertId);
                List<ConcertBookingLink> links = request.bookingLinks().stream()
                        .map(link -> ConcertBookingLink.builder()
                                .concertId(concertId)
                                .name(link.name())
                                .url(link.url())
                                .build())
                        .toList();
                concertBookingLinkRepository.saveAll(links);
            }
        }
    }

    /**
     * PENDING 공연을 거절한다. 상태를 EXCLUDED로 변경하고 후보 아티스트와 확정 매핑 목록을 삭제한다.
     *
     * @throws ConcertNotFoundException   존재하지 않는 공연 ID
     * @throws ConcertNotPendingException 공연이 PENDING 상태가 아닌 경우
     */
    @Transactional
    public void rejectConcert(Long concertId) {
        Concert concert = concertRepository.findById(concertId)
                .orElseThrow(ConcertNotFoundException::new);
        if (concert.getStatus() != ConcertStatus.PENDING) {
            throw new ConcertNotPendingException();
        }
        concert.forceChangeStatus(ConcertStatus.EXCLUDED);
        concertArtistCandidateRepository.deleteByConcertId(concertId);
        concertArtistRepository.deleteByConcertId(concertId);
    }

    /**
     * PENDING 공연에 후보 아티스트를 추가한다. concert_artist_candidate에 저장한다.
     *
     * @throws ConcertNotFoundException            존재하지 않는 공연 ID
     * @throws ConcertNotPendingException          공연이 PENDING 상태가 아닌 경우
     * @throws ArtistNotFoundException             존재하지 않는 아티스트 ID
     * @throws ConcertArtistAlreadyExistsException 이미 후보로 등록된 아티스트
     */
    @Transactional
    public void assignCandidateToConcert(Long concertId, Long artistId) {
        Concert concert = concertRepository.findById(concertId)
                .orElseThrow(ConcertNotFoundException::new);
        if (concert.getStatus() != ConcertStatus.PENDING) {
            throw new ConcertNotPendingException();
        }
        if (!artistRepository.existsById(artistId)) {
            throw new ArtistNotFoundException();
        }
        if (concertArtistCandidateRepository.existsByConcertIdAndArtistId(concertId, artistId)) {
            throw new ConcertArtistAlreadyExistsException();
        }
        concertArtistCandidateRepository.save(ConcertArtistCandidate.builder()
                .concertId(concertId)
                .artistId(artistId)
                .build());
    }

    /**
     * PENDING 공연에서 후보 아티스트를 제거한다. concert_artist_candidate에서 삭제한다.
     *
     * @throws ConcertNotFoundException       존재하지 않는 공연 ID
     * @throws ConcertNotPendingException     공연이 PENDING 상태가 아닌 경우
     * @throws ArtistNotFoundException        존재하지 않는 아티스트 ID
     * @throws ConcertArtistNotFoundException 해당 공연의 후보로 등록되지 않은 아티스트
     */
    @Transactional
    public void removeCandidateFromConcert(Long concertId, Long artistId) {
        Concert concert = concertRepository.findById(concertId)
                .orElseThrow(ConcertNotFoundException::new);
        if (concert.getStatus() != ConcertStatus.PENDING) {
            throw new ConcertNotPendingException();
        }
        if (!artistRepository.existsById(artistId)) {
            throw new ArtistNotFoundException();
        }
        ConcertArtistCandidate candidate = concertArtistCandidateRepository
                .findByConcertIdAndArtistId(concertId, artistId)
                .orElseThrow(ConcertArtistNotFoundException::new);
        concertArtistCandidateRepository.delete(candidate);
    }

    /**
     * 확정 공연(UPCOMING·ONGOING·ENDED)에 아티스트를 직접 매핑한다. concert_artist에 바로 저장한다.
     * 공연 상태가 UPCOMING 또는 ONGOING이면 해당 아티스트의 is_coming을 true로 갱신한다.
     *
     * @throws ConcertNotFoundException            존재하지 않는 공연 ID
     * @throws ConcertIsPendingException           공연이 PENDING 상태인 경우 — /candidates 엔드포인트를 사용해야 함
     * @throws ArtistNotFoundException             존재하지 않는 아티스트 ID
     * @throws ConcertArtistAlreadyExistsException 이미 매핑된 아티스트
     */
    @Transactional
    public void assignArtistToConcert(Long concertId, Long artistId) {
        Concert concert = concertRepository.findById(concertId)
                .orElseThrow(ConcertNotFoundException::new);
        if (concert.getStatus() == ConcertStatus.PENDING) {
            throw new ConcertIsPendingException();
        }
        Artist artist = artistRepository.findById(artistId)
                .orElseThrow(ArtistNotFoundException::new);
        if (concertArtistRepository.existsByConcertIdAndArtistId(concertId, artistId)) {
            throw new ConcertArtistAlreadyExistsException();
        }
        concertArtistRepository.save(ConcertArtist.builder()
                .concertId(concertId)
                .artistId(artistId)
                .build());

        if (concert.getStatus() == ConcertStatus.UPCOMING || concert.getStatus() == ConcertStatus.ONGOING) {
            artist.updateIsComing(true);
        }
    }

    /**
     * 확정 공연(UPCOMING·ONGOING·ENDED)에서 아티스트 매핑을 제거한다.
     * 공연이 UPCOMING 또는 ONGOING이면 해당 아티스트의 다른 활성 공연 존재 여부로 is_coming을 재계산한다.
     *
     * @throws ConcertNotFoundException       존재하지 않는 공연 ID
     * @throws ConcertIsPendingException      공연이 PENDING 상태인 경우 — /candidates 엔드포인트를 사용해야 함
     * @throws ArtistNotFoundException        존재하지 않는 아티스트 ID
     * @throws ConcertArtistNotFoundException 해당 공연에 매핑되지 않은 아티스트
     */
    @Transactional
    public void removeArtistFromConcert(Long concertId, Long artistId) {
        Concert concert = concertRepository.findById(concertId)
                .orElseThrow(ConcertNotFoundException::new);
        if (concert.getStatus() == ConcertStatus.PENDING) {
            throw new ConcertIsPendingException();
        }
        Artist artist = artistRepository.findById(artistId)
                .orElseThrow(ArtistNotFoundException::new);
        ConcertArtist concertArtist = concertArtistRepository.findByConcertIdAndArtistId(concertId, artistId)
                .orElseThrow(ConcertArtistNotFoundException::new);
        concertArtistRepository.delete(concertArtist);

        List<ConcertStatus> activeStatuses = List.of(ConcertStatus.UPCOMING, ConcertStatus.ONGOING);
        if (activeStatuses.contains(concert.getStatus())) {
            artist.updateIsComing(concertRepository.existsActiveByArtistId(artistId, activeStatuses));
        }
    }

    /**
     * DB 등록 아티스트를 이름(별칭 포함)으로 검색해 id·name만 반환한다.
     */
    public PageResponse<AdminArtistSearchResult> searchLocalArtists(String name, Pageable pageable) {
        return PageResponse.from(
                artistRepository.findByNameOrAliasContainingIgnoreCase(LikeEscapeUtils.escape(name), pageable)
                        .map(artist -> new AdminArtistSearchResult(artist.getId(), artist.getName()))
        );
    }

    /**
     * MusicBrainz에서 아티스트명으로 후보를 검색한다.
     */
    public List<DataArtistSearchResult> searchArtists(String name) {
        return dataPipelineClient.searchArtists(name);
    }

    /**
     * KOPIS에서 공연명으로 후보를 검색한다.
     */
    public List<DataConcertSearchResult> searchConcerts(String title) {
        return dataPipelineClient.searchConcerts(title);
    }

    /**
     * MBID 기반으로 아티스트를 동기 수집한다. 수집 결과를 반환한다.
     * 동일 MBID에 대한 요청이 이미 처리 중이면 Data 파이프라인까지 가지 않고 즉시 거부한다.
     * 수집 봇 요청은 잠금 안에서 기존 MBID를 확인해, 있으면 Data를 부르지 않고 already_exists를 반환한다.
     *
     * @throws PipelineConflictException 동일 MBID에 대한 수집 요청이 이미 처리 중인 경우
     */
    public PipelineArtistCollectResult collectArtist(AdminArtistCollectRequest request, boolean isBot) {
        String mbid = request.mbid();
        String lockToken = artistCollectLockRepository.tryLock(mbid);
        if (lockToken == null) {
            throw new PipelineConflictException();
        }
        try {
            if (isBot) {
                Optional<Artist> existing = artistRepository.findByMbid(mbid);
                if (existing.isPresent()) {
                    Artist artist = existing.get();
                    return new PipelineArtistCollectResult(
                            false, artist.getId(), artist.getMbid(), artist.getName(),
                            null, null, "already_exists");
                }
            }
            return dataPipelineClient.collectArtist(mbid);
        } finally {
            try {
                artistCollectLockRepository.unlock(mbid, lockToken);
            } catch (Exception e) {
                log.warn("Failed to release artist collect lock: mbid={}", mbid, e);
            }
        }
    }

    /**
     * KOPIS ID 기반으로 공연을 동기 수집한다. 수집 결과를 반환한다.
     */
    public PipelineConcertCollectResult collectConcert(AdminConcertCollectRequest request) {
        return dataPipelineClient.collectConcert(request.kopisId());
    }

    /**
     * Data 파이프라인에 특정 아티스트의 릴리즈 수집을 트리거한다.
     */
    public void triggerArtistReleases(Long artistId) {
        dataPipelineClient.triggerArtistReleases(artistId);
    }

    /**
     * 특정 공연의 셋리스트를 동기 수집한다. 수집 결과를 반환한다.
     */
    public PipelineSetlistCollectResult triggerConcertSetlist(Long concertId) {
        return dataPipelineClient.collectConcertSetlist(concertId);
    }

    private Map<Long, String> buildKoreanNameMap(List<Long> artistIds) {
        if (artistIds.isEmpty()) {
            return Map.of();
        }
        return artistAliasRepository.findByArtistIdInAndLocale(artistIds, "ko").stream()
                .sorted(java.util.Comparator.comparingLong(ArtistAlias::getId))
                .collect(Collectors.toMap(ArtistAlias::getArtistId, ArtistAlias::getName, (existing, replacement) -> existing));
    }

    private ConcertStatus computeStatusFromDates(LocalDate startDate, LocalDate endDate) {
        LocalDate today = LocalDate.now();
        if (today.isBefore(startDate)) {
            return ConcertStatus.UPCOMING;
        }
        if (!today.isAfter(endDate)) {
            return ConcertStatus.ONGOING;
        }
        return ConcertStatus.ENDED;
    }
}
