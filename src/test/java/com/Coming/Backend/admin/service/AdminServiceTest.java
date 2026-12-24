package com.Coming.Backend.admin.service;

import com.Coming.Backend.concert.exception.ConcertPosterInvalidException;
import com.Coming.Backend.auth.exception.UserNotFoundException;
import com.Coming.Backend.auth.service.ProfileImageService;
import com.Coming.Backend.admin.client.DataPipelineClient;
import com.Coming.Backend.admin.dto.AdminArtistCollectRequest;
import com.Coming.Backend.admin.dto.AdminArtistSearchResult;
import com.Coming.Backend.admin.dto.AdminArtistUpdateRequest;
import com.Coming.Backend.admin.dto.AdminConcertApproveRequest;
import com.Coming.Backend.admin.dto.AdminConcertCollectRequest;
import com.Coming.Backend.admin.dto.AdminConcertCreateRequest;
import com.Coming.Backend.admin.dto.AdminConcertCreateResponse;
import com.Coming.Backend.admin.dto.AdminConcertDetailResponse;
import com.Coming.Backend.admin.dto.AdminConcertStateUpdateRequest;
import com.Coming.Backend.admin.dto.AdminConcertUpdateRequest;
import com.Coming.Backend.admin.dto.AdminExcludedConcertResponse;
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
import com.Coming.Backend.admin.dto.AdminUserListItemResponse;
import com.Coming.Backend.admin.dto.AdminUserSuspendRequest;
import com.Coming.Backend.admin.dto.BookingLinkRequest;
import com.Coming.Backend.admin.dto.DataArtistSearchResult;
import com.Coming.Backend.admin.dto.DataConcertSearchResult;
import com.Coming.Backend.admin.dto.PipelineArtistCollectResult;
import com.Coming.Backend.admin.dto.PipelineConcertCollectResult;
import com.Coming.Backend.admin.dto.AdminArtistDetailResponse;
import com.Coming.Backend.admin.exception.BotAccountProtectedException;
import com.Coming.Backend.admin.exception.PipelineConflictException;
import com.Coming.Backend.admin.exception.PipelineTimeoutException;
import com.Coming.Backend.admin.repository.ArtistCollectLockRepository;
import com.Coming.Backend.artist.entity.Artist;
import com.Coming.Backend.artist.entity.ArtistAlias;
import com.Coming.Backend.artist.entity.ArtistUrl;
import com.Coming.Backend.artist.exception.ArtistNotFoundException;
import com.Coming.Backend.artist.repository.ArtistAliasRepository;
import com.Coming.Backend.artist.repository.ArtistRepository;
import com.Coming.Backend.artist.repository.ArtistUrlRepository;
import com.Coming.Backend.auth.dto.SuspensionCommand;
import com.Coming.Backend.auth.entity.SuspensionDuration;
import com.Coming.Backend.auth.entity.User;
import com.Coming.Backend.auth.entity.UserRole;
import com.Coming.Backend.auth.entity.UserStatus;
import com.Coming.Backend.auth.repository.UserRepository;
import com.Coming.Backend.auth.service.SuspensionService;
import com.Coming.Backend.auth.service.WithdrawalService;
import com.Coming.Backend.common.response.PageResponse;
import com.Coming.Backend.common.util.TiptapContentCodec;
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
import com.Coming.Backend.post.entity.Comment;
import com.Coming.Backend.post.entity.Post;
import com.Coming.Backend.post.repository.CommentRepository;
import com.Coming.Backend.post.repository.PostRepository;
import com.Coming.Backend.post.service.CommentService;
import com.Coming.Backend.post.service.PostService;
import com.Coming.Backend.report.entity.Report;
import com.Coming.Backend.report.entity.ReportReason;
import com.Coming.Backend.report.entity.ReportStatus;
import com.Coming.Backend.report.entity.ReportTargetType;
import com.Coming.Backend.report.exception.ReportNotFoundException;
import com.Coming.Backend.report.exception.ReportTargetNotFoundException;
import com.Coming.Backend.report.repository.ReportRepository;
import com.Coming.Backend.common.exception.ContentImageInvalidException;
import com.Coming.Backend.common.exception.ContentInvalidFormatException;
import com.Coming.Backend.common.exception.ContentTooLongException;
import com.Coming.Backend.common.exception.ErrorCode;
import com.Coming.Backend.common.exception.InvalidInputException;
import com.Coming.Backend.upload.entity.ImageUploadTargetType;
import com.Coming.Backend.upload.entity.UploadPurpose;
import com.Coming.Backend.upload.service.ImageUploadAttachmentService;
import com.Coming.Backend.upload.service.ImageUploadAttachmentService.AttachmentPlan;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class AdminServiceTest {

    @InjectMocks
    private AdminService adminService;

    @Mock
    private ArtistRepository artistRepository;

    @Mock
    private ArtistAliasRepository artistAliasRepository;

    @Mock
    private ArtistUrlRepository artistUrlRepository;

    @Mock
    private InquiryRepository inquiryRepository;

    @Mock
    private NoticeRepository noticeRepository;

    @Mock
    private ReportRepository reportRepository;

    @Mock
    private PostService postService;

    @Mock
    private CommentService commentService;

    @Mock
    private UserRepository userRepository;

    @Mock
    private ConcertRepository concertRepository;

    @Mock
    private ConcertArtistRepository concertArtistRepository;

    @Mock
    private ConcertArtistCandidateRepository concertArtistCandidateRepository;

    @Mock
    private ConcertBookingLinkRepository concertBookingLinkRepository;


    @Mock
    private DataPipelineClient dataPipelineClient;

    @Mock
    private ArtistCollectLockRepository artistCollectLockRepository;

    @Mock
    private PostRepository postRepository;

    @Mock
    private CommentRepository commentRepository;

    @Mock
    private SuspensionService suspensionService;

    @Mock
    private WithdrawalService withdrawalService;

    @Mock
    private ImageUploadAttachmentService imageUploadAttachmentService;

    @Mock
    private ProfileImageService profileImageService;

    private static final String NOTICE_IMAGE_URL = "https://img.comingg.com/notices/2026/12/a.webp";

    private Map<String, Object> noticeContentWithImage() {
        return Map.of("type", "doc", "content", List.of(
                Map.of("type", "image", "attrs", Map.of("src", NOTICE_IMAGE_URL, "width", 800, "height", 600))));
    }

    private static final Long USER_ID = 10L;
    private static final Long INQUIRY_ID = 1L;
    private static final Long TARGET_ID = 100L;
    private static final Long ARTIST_ID = 20L;
    private static final Long NOTICE_ID = 1L;
    private static final Long ADMIN_ID = 5L;
    private static final Long REPORT_ID = 1L;
    private static final Long REPORTER_ID = 30L;
    private static final Long TARGET_AUTHOR_ID = 40L;
    private static final Pageable PAGEABLE = PageRequest.of(0, 20);
    private static final LocalDateTime CREATED_AT = LocalDateTime.of(2025, 8, 20, 0, 0);

    private Inquiry buildInquiry(InquiryType type, InquiryStatus status, String adminNote) {
        Inquiry inquiry = Inquiry.builder()
                .id(INQUIRY_ID)
                .userId(USER_ID)
                .type(type)
                .targetId(TARGET_ID)
                .title("아티스트 정보 오류 신고")
                .content("아티스트 이름이 잘못되어 있습니다.")
                .status(status)
                .adminNote(adminNote)
                .build();
        ReflectionTestUtils.setField(inquiry, "createdAt", CREATED_AT);
        return inquiry;
    }

    private User buildUser(Long id, String nickname) {
        return User.builder()
                .id(id)
                .provider("google")
                .providerId("provider-id-" + id)
                .nickname(nickname)
                .role(UserRole.USER)
                .status(UserStatus.ACTIVE)
                .build();
    }

    private Notice buildNotice(Long id, String title, String content, boolean active) {
        Notice notice = Notice.builder()
                .id(id)
                .userId(ADMIN_ID)
                .title(title)
                .content(content)
                .active(active)
                .build();
        ReflectionTestUtils.setField(notice, "createdAt", CREATED_AT);
        return notice;
    }

    /**
     * text 텍스트 노드 하나를 가진 Tiptap 문서. 요청 바디를 역직렬화한 것과 같은 Map/List 형태다.
     */
    private Map<String, Object> noticeContent(String text) {
        return Map.of("type", "doc", "content", List.of(
                Map.of("type", "paragraph", "content", List.of(
                        Map.of("type", "text", "text", text)
                ))
        ));
    }

    /**
     * noticeContent(text)를 직렬화한 JSON 문자열. Notice 엔티티에 저장되는 값이다.
     */
    private String noticeContentJson(String text) {
        return TiptapContentCodec.sanitize(noticeContent(text)).json();
    }

    /**
     * 허용 목록에 없는 노드(codeBlock)를 포함한 Tiptap 문서. 형식 위반 검증용.
     */
    private Map<String, Object> contentWithDisallowedNode() {
        return Map.of("type", "doc", "content", List.of(
                Map.of("type", "codeBlock", "content", List.of(Map.of("type", "text", "text", "x")))
        ));
    }

    private Report buildReport(ReportTargetType targetType, Long targetId, ReportStatus status) {
        Report report = Report.builder()
                .id(REPORT_ID)
                .reporterId(REPORTER_ID)
                .targetType(targetType)
                .targetId(targetId)
                .reason(ReportReason.SPAM)
                .detail("광고성 게시글입니다.")
                .status(status)
                .build();
        ReflectionTestUtils.setField(report, "createdAt", CREATED_AT);
        return report;
    }

    @Test
    void should_update_all_fields_when_full_update_request_given() {
        // given
        Artist artist = Artist.builder()
                .mbid("some-mbid-123")
                .name("IU")
                .sortName("IU")
                .isComing(false)
                .build();
        AdminArtistUpdateRequest request = new AdminArtistUpdateRequest(
                "아이유",
                "Iu, Lee Ji Eun",
                null,
                null,
                null
        );
        given(artistRepository.findById(1L)).willReturn(Optional.of(artist));

        // when
        adminService.updateArtist(1L, request);

        // then
        assertThat(artist.getName()).isEqualTo("아이유");
        assertThat(artist.getSortName()).isEqualTo("Iu, Lee Ji Eun");
    }

    @Test
    void should_not_overwrite_null_fields_when_partial_update_request_given() {
        // given
        Artist artist = Artist.builder()
                .mbid("some-mbid-123")
                .name("IU")
                .sortName("IU")
                .isComing(false)
                .build();
        AdminArtistUpdateRequest request = new AdminArtistUpdateRequest("아이유", null, null, null, null);
        given(artistRepository.findById(1L)).willReturn(Optional.of(artist));

        // when
        adminService.updateArtist(1L, request);

        // then
        assertThat(artist.getName()).isEqualTo("아이유");
        assertThat(artist.getSortName()).isEqualTo("IU");
    }

    @Test
    void should_throw_artist_not_found_exception_when_invalid_id_given() {
        // given
        given(artistRepository.findById(999L)).willReturn(Optional.empty());

        // when & then
        assertThatThrownBy(() -> adminService.updateArtist(999L, new AdminArtistUpdateRequest("IU", null, null, null, null)))
                .isInstanceOf(ArtistNotFoundException.class);
    }

    @Test
    void should_only_insert_new_aliases_and_not_reinsert_existing_ones() {
        // given - DB: ja=["ヨアソビ"], 요청: ja=["ヨアソビ", "よあそび"] → "よあそび"만 추가
        Artist artist = Artist.builder().mbid("mbid-1").name("YOASOBI").isComing(false).build();
        ArtistAlias existingJa = ArtistAlias.builder().artistId(1L).name("ヨアソビ").locale("ja").build();
        AdminArtistUpdateRequest.AliasesRequest aliases = new AdminArtistUpdateRequest.AliasesRequest(
                List.of("ヨアソビ", "よあそび"), List.of(), List.of());
        AdminArtistUpdateRequest request = new AdminArtistUpdateRequest(null, null, null, aliases, null);
        given(artistRepository.findById(1L)).willReturn(Optional.of(artist));
        given(artistAliasRepository.findByArtistId(1L)).willReturn(List.of(existingJa));

        // when
        adminService.updateArtist(1L, request);

        // then - 기존 "ヨアソビ"는 건드리지 않고, "よあそび"만 신규 저장
        verify(artistAliasRepository, never()).deleteAll(any(List.class));
        ArgumentCaptor<List<ArtistAlias>> captor = ArgumentCaptor.forClass(List.class);
        verify(artistAliasRepository).saveAll(captor.capture());
        assertThat(captor.getValue()).hasSize(1);
        assertThat(captor.getValue().get(0).getName()).isEqualTo("よあそび");
        assertThat(captor.getValue().get(0).getLocale()).isEqualTo("ja");
    }

    @Test
    void should_only_delete_removed_aliases_when_alias_removed_from_list() {
        // given - DB: ja=["ヨアソビ", "よあそび"], 요청: ja=["ヨアソビ"] → "よあそび"만 삭제
        Artist artist = Artist.builder().mbid("mbid-1").name("YOASOBI").isComing(false).build();
        ArtistAlias alias1 = ArtistAlias.builder().artistId(1L).name("ヨアソビ").locale("ja").build();
        ArtistAlias alias2 = ArtistAlias.builder().artistId(1L).name("よあそび").locale("ja").build();
        AdminArtistUpdateRequest.AliasesRequest aliases = new AdminArtistUpdateRequest.AliasesRequest(
                List.of("ヨアソビ"), List.of(), List.of());
        AdminArtistUpdateRequest request = new AdminArtistUpdateRequest(null, null, null, aliases, null);
        given(artistRepository.findById(1L)).willReturn(Optional.of(artist));
        given(artistAliasRepository.findByArtistId(1L)).willReturn(List.of(alias1, alias2));

        // when
        adminService.updateArtist(1L, request);

        // then - "よあそび"만 삭제, "ヨアソビ"는 그대로 유지
        ArgumentCaptor<List<ArtistAlias>> deleteCaptor = ArgumentCaptor.forClass(List.class);
        verify(artistAliasRepository).deleteAll(deleteCaptor.capture());
        assertThat(deleteCaptor.getValue()).hasSize(1);
        assertThat(deleteCaptor.getValue().get(0).getName()).isEqualTo("よあそび");
        verify(artistAliasRepository, never()).saveAll(any());
    }

    @Test
    void should_delete_all_locale_aliases_when_empty_list_given() {
        // given - DB: ja=["ヨアソビ"], 요청: ja=[] → 전체 삭제
        Artist artist = Artist.builder().mbid("mbid-1").name("YOASOBI").isComing(false).build();
        ArtistAlias existing = ArtistAlias.builder().artistId(1L).name("ヨアソビ").locale("ja").build();
        AdminArtistUpdateRequest.AliasesRequest aliases = new AdminArtistUpdateRequest.AliasesRequest(
                List.of(), List.of(), List.of());
        AdminArtistUpdateRequest request = new AdminArtistUpdateRequest(null, null, null, aliases, null);
        given(artistRepository.findById(1L)).willReturn(Optional.of(artist));
        given(artistAliasRepository.findByArtistId(1L)).willReturn(List.of(existing));

        // when
        adminService.updateArtist(1L, request);

        // then
        ArgumentCaptor<List<ArtistAlias>> captor = ArgumentCaptor.forClass(List.class);
        verify(artistAliasRepository).deleteAll(captor.capture());
        assertThat(captor.getValue()).hasSize(1);
        verify(artistAliasRepository, never()).saveAll(any());
    }

    @Test
    void should_not_touch_aliases_when_aliases_field_is_null() {
        // given
        Artist artist = Artist.builder().mbid("mbid-1").name("YOASOBI").isComing(false).build();
        AdminArtistUpdateRequest request = new AdminArtistUpdateRequest("요아소비", null, null, null, null);
        given(artistRepository.findById(1L)).willReturn(Optional.of(artist));

        // when
        adminService.updateArtist(1L, request);

        // then
        verify(artistAliasRepository, never()).findByArtistId(any());
        verify(artistAliasRepository, never()).deleteAll(any(List.class));
        verify(artistAliasRepository, never()).saveAll(any());
    }

    // -------------------------------------------------------------------------
    // updateArtist — imageUrl
    // -------------------------------------------------------------------------

    @Test
    void should_not_change_image_url_when_image_url_is_null() {
        // given
        Artist artist = Artist.builder().mbid("mbid-1").name("YOASOBI").imageUrl("https://example.com/before.jpg").isComing(false).build();
        AdminArtistUpdateRequest request = new AdminArtistUpdateRequest(null, null, null, null, null);
        given(artistRepository.findById(1L)).willReturn(Optional.of(artist));

        // when
        adminService.updateArtist(1L, request);

        // then
        assertThat(artist.getImageUrl()).isEqualTo("https://example.com/before.jpg");
    }

    @Test
    void should_delete_image_url_when_empty_string_given() {
        // given
        Artist artist = Artist.builder().mbid("mbid-1").name("YOASOBI").imageUrl("https://example.com/before.jpg").isComing(false).build();
        AdminArtistUpdateRequest request = new AdminArtistUpdateRequest(null, null, "", null, null);
        given(artistRepository.findById(1L)).willReturn(Optional.of(artist));

        // when
        adminService.updateArtist(1L, request);

        // then
        assertThat(artist.getImageUrl()).isNull();
    }

    @Test
    void should_update_image_url_when_value_given() {
        // given
        Artist artist = Artist.builder().mbid("mbid-1").name("YOASOBI").imageUrl("https://example.com/before.jpg").isComing(false).build();
        AdminArtistUpdateRequest request = new AdminArtistUpdateRequest(null, null, "https://example.com/after.jpg", null, null);
        given(artistRepository.findById(1L)).willReturn(Optional.of(artist));

        // when
        adminService.updateArtist(1L, request);

        // then
        assertThat(artist.getImageUrl()).isEqualTo("https://example.com/after.jpg");
    }

    // -------------------------------------------------------------------------
    // updateArtist — links
    // -------------------------------------------------------------------------

    @Test
    void should_not_touch_links_when_links_field_is_null() {
        // given
        Artist artist = Artist.builder().mbid("mbid-1").name("YOASOBI").isComing(false).build();
        AdminArtistUpdateRequest request = new AdminArtistUpdateRequest(null, null, null, null, null);
        given(artistRepository.findById(1L)).willReturn(Optional.of(artist));

        // when
        adminService.updateArtist(1L, request);

        // then
        verify(artistUrlRepository, never()).deleteByArtistId(any());
        verify(artistUrlRepository, never()).saveAll(any());
    }

    @Test
    void should_only_delete_links_when_empty_list_given() {
        // given
        Artist artist = Artist.builder().mbid("mbid-1").name("YOASOBI").isComing(false).build();
        AdminArtistUpdateRequest request = new AdminArtistUpdateRequest(null, null, null, null, List.of());
        given(artistRepository.findById(1L)).willReturn(Optional.of(artist));

        // when
        adminService.updateArtist(1L, request);

        // then
        verify(artistUrlRepository).deleteByArtistId(1L);
        verify(artistUrlRepository, never()).saveAll(any());
    }

    @Test
    void should_replace_links_when_links_given() {
        // given
        Artist artist = Artist.builder().mbid("mbid-1").name("YOASOBI").isComing(false).build();
        List<AdminArtistUpdateRequest.LinkRequest> links = List.of(
                new AdminArtistUpdateRequest.LinkRequest("twitter", "https://twitter.com/yoasobi"),
                new AdminArtistUpdateRequest.LinkRequest("instagram", "https://instagram.com/yoasobi")
        );
        AdminArtistUpdateRequest request = new AdminArtistUpdateRequest(null, null, null, null, links);
        given(artistRepository.findById(1L)).willReturn(Optional.of(artist));

        // when
        adminService.updateArtist(1L, request);

        // then
        verify(artistUrlRepository).deleteByArtistId(1L);
        ArgumentCaptor<List<ArtistUrl>> captor = ArgumentCaptor.forClass(List.class);
        verify(artistUrlRepository).saveAll(captor.capture());
        assertThat(captor.getValue()).hasSize(2);
        assertThat(captor.getValue().get(0).getType()).isEqualTo("twitter");
        assertThat(captor.getValue().get(0).getUrl()).isEqualTo("https://twitter.com/yoasobi");
        assertThat(captor.getValue().get(1).getType()).isEqualTo("instagram");
        assertThat(captor.getValue().get(1).getUrl()).isEqualTo("https://instagram.com/yoasobi");
    }

    @Test
    void should_throw_invalid_input_exception_when_duplicate_link_type_given() {
        // given
        Artist artist = Artist.builder().mbid("mbid-1").name("YOASOBI").isComing(false).build();
        List<AdminArtistUpdateRequest.LinkRequest> links = List.of(
                new AdminArtistUpdateRequest.LinkRequest("twitter", "https://twitter.com/yoasobi"),
                new AdminArtistUpdateRequest.LinkRequest("twitter", "https://twitter.com/yoasobi_official")
        );
        AdminArtistUpdateRequest request = new AdminArtistUpdateRequest(null, null, null, null, links);
        given(artistRepository.findById(1L)).willReturn(Optional.of(artist));

        // when & then
        assertThatThrownBy(() -> adminService.updateArtist(1L, request))
                .isInstanceOf(InvalidInputException.class);
        verify(artistUrlRepository, never()).deleteByArtistId(any());
        verify(artistUrlRepository, never()).saveAll(any());
    }

    // -------------------------------------------------------------------------
    // getAdminArtist
    // -------------------------------------------------------------------------

    @Test
    void should_return_artist_with_grouped_aliases_when_valid_id_given() {
        // given
        Artist artist = Artist.builder().mbid("mbid-1").name("YOASOBI").isComing(true).build();
        ReflectionTestUtils.setField(artist, "id", ARTIST_ID);
        List<ArtistAlias> aliases = List.of(
                ArtistAlias.builder().artistId(ARTIST_ID).name("ヨアソビ").locale("ja").build(),
                ArtistAlias.builder().artistId(ARTIST_ID).name("よあそび").locale("ja").build(),
                ArtistAlias.builder().artistId(ARTIST_ID).name("YOASOBI").locale("en").build()
        );
        given(artistRepository.findById(ARTIST_ID)).willReturn(Optional.of(artist));
        given(artistAliasRepository.findByArtistId(ARTIST_ID)).willReturn(aliases);

        // when
        AdminArtistDetailResponse response = adminService.getAdminArtist(ARTIST_ID);

        // then
        assertThat(response.id()).isEqualTo(ARTIST_ID);
        assertThat(response.name()).isEqualTo("YOASOBI");
        assertThat(response.aliases().ja()).containsExactlyInAnyOrder("ヨアソビ", "よあそび");
        assertThat(response.aliases().en()).containsExactly("YOASOBI");
        assertThat(response.aliases().ko()).isEmpty();
    }

    @Test
    void should_return_empty_alias_lists_when_no_aliases_exist() {
        // given
        Artist artist = Artist.builder().mbid("mbid-1").name("IU").isComing(true).build();
        ReflectionTestUtils.setField(artist, "id", ARTIST_ID);
        given(artistRepository.findById(ARTIST_ID)).willReturn(Optional.of(artist));
        given(artistAliasRepository.findByArtistId(ARTIST_ID)).willReturn(List.of());

        // when
        AdminArtistDetailResponse response = adminService.getAdminArtist(ARTIST_ID);

        // then
        assertThat(response.aliases().ja()).isEmpty();
        assertThat(response.aliases().en()).isEmpty();
        assertThat(response.aliases().ko()).isEmpty();
    }

    @Test
    void should_throw_artist_not_found_when_get_admin_artist_with_invalid_id() {
        // given
        given(artistRepository.findById(999L)).willReturn(Optional.empty());

        // when & then
        assertThatThrownBy(() -> adminService.getAdminArtist(999L))
                .isInstanceOf(ArtistNotFoundException.class);
    }

    @Test
    void should_return_image_url_and_links_when_valid_id_given() {
        // given
        Artist artist = Artist.builder().mbid("mbid-1").name("YOASOBI").imageUrl("https://example.com/yoasobi.jpg").isComing(true).build();
        ReflectionTestUtils.setField(artist, "id", ARTIST_ID);
        List<ArtistUrl> links = List.of(
                ArtistUrl.builder().artistId(ARTIST_ID).type("twitter").url("https://twitter.com/yoasobi").build()
        );
        given(artistRepository.findById(ARTIST_ID)).willReturn(Optional.of(artist));
        given(artistAliasRepository.findByArtistId(ARTIST_ID)).willReturn(List.of());
        given(artistUrlRepository.findByArtistId(ARTIST_ID)).willReturn(links);

        // when
        AdminArtistDetailResponse response = adminService.getAdminArtist(ARTIST_ID);

        // then
        assertThat(response.imageUrl()).isEqualTo("https://example.com/yoasobi.jpg");
        assertThat(response.links()).hasSize(1);
        assertThat(response.links().get(0).type()).isEqualTo("twitter");
        assertThat(response.links().get(0).url()).isEqualTo("https://twitter.com/yoasobi");
    }

    @Test
    void should_return_empty_links_when_no_links_exist() {
        // given
        Artist artist = Artist.builder().mbid("mbid-1").name("YOASOBI").isComing(true).build();
        ReflectionTestUtils.setField(artist, "id", ARTIST_ID);
        given(artistRepository.findById(ARTIST_ID)).willReturn(Optional.of(artist));
        given(artistAliasRepository.findByArtistId(ARTIST_ID)).willReturn(List.of());
        given(artistUrlRepository.findByArtistId(ARTIST_ID)).willReturn(List.of());

        // when
        AdminArtistDetailResponse response = adminService.getAdminArtist(ARTIST_ID);

        // then
        assertThat(response.links()).isEmpty();
    }

    // -------------------------------------------------------------------------
    // getInquiries
    // -------------------------------------------------------------------------

    @Test
    void should_return_empty_user_nickname_when_inquiry_author_has_withdrawn() {
        // given
        Inquiry inquiry = buildInquiry(InquiryType.ARTIST, InquiryStatus.PENDING, null);
        Page<Inquiry> page = new PageImpl<>(List.of(inquiry), PAGEABLE, 1);
        given(inquiryRepository.findAll(PAGEABLE)).willReturn(page);
        given(userRepository.findAllByIdIn(List.of(USER_ID))).willReturn(List.of(buildUser(USER_ID, null)));

        // when
        PageResponse<AdminInquiryListItemResponse> response = adminService.getInquiries(null, null, PAGEABLE);

        // then
        assertThat(response.content().get(0).userNickname()).isEmpty();
    }

    @Test
    void should_call_find_all_when_type_and_status_are_null() {
        // given
        Inquiry inquiry = buildInquiry(InquiryType.ARTIST, InquiryStatus.PENDING, null);
        Page<Inquiry> page = new PageImpl<>(List.of(inquiry), PAGEABLE, 1);
        given(inquiryRepository.findAll(PAGEABLE)).willReturn(page);
        given(userRepository.findAllByIdIn(List.of(USER_ID))).willReturn(List.of(buildUser(USER_ID, "닉네임")));

        // when
        PageResponse<AdminInquiryListItemResponse> response = adminService.getInquiries(null, null, PAGEABLE);

        // then
        verify(inquiryRepository).findAll(PAGEABLE);
        assertThat(response.content()).hasSize(1);
    }

    @Test
    void should_call_find_all_by_type_when_only_type_given() {
        // given
        Inquiry inquiry = buildInquiry(InquiryType.ARTIST, InquiryStatus.PENDING, null);
        Page<Inquiry> page = new PageImpl<>(List.of(inquiry), PAGEABLE, 1);
        given(inquiryRepository.findAllByType(InquiryType.ARTIST, PAGEABLE)).willReturn(page);
        given(userRepository.findAllByIdIn(List.of(USER_ID))).willReturn(List.of(buildUser(USER_ID, "닉네임")));

        // when
        PageResponse<AdminInquiryListItemResponse> response = adminService.getInquiries(InquiryType.ARTIST, null, PAGEABLE);

        // then
        verify(inquiryRepository).findAllByType(InquiryType.ARTIST, PAGEABLE);
        assertThat(response.content()).hasSize(1);
    }

    @Test
    void should_call_find_all_by_status_when_only_status_given() {
        // given
        Inquiry inquiry = buildInquiry(InquiryType.ARTIST, InquiryStatus.PENDING, null);
        Page<Inquiry> page = new PageImpl<>(List.of(inquiry), PAGEABLE, 1);
        given(inquiryRepository.findAllByStatus(InquiryStatus.PENDING, PAGEABLE)).willReturn(page);
        given(userRepository.findAllByIdIn(List.of(USER_ID))).willReturn(List.of(buildUser(USER_ID, "닉네임")));

        // when
        PageResponse<AdminInquiryListItemResponse> response = adminService.getInquiries(null, InquiryStatus.PENDING, PAGEABLE);

        // then
        verify(inquiryRepository).findAllByStatus(InquiryStatus.PENDING, PAGEABLE);
        assertThat(response.content()).hasSize(1);
    }

    @Test
    void should_call_find_all_by_type_and_status_when_both_given() {
        // given
        Inquiry inquiry = buildInquiry(InquiryType.ARTIST, InquiryStatus.PENDING, null);
        Page<Inquiry> page = new PageImpl<>(List.of(inquiry), PAGEABLE, 1);
        given(inquiryRepository.findAllByTypeAndStatus(InquiryType.ARTIST, InquiryStatus.PENDING, PAGEABLE)).willReturn(page);
        given(userRepository.findAllByIdIn(List.of(USER_ID))).willReturn(List.of(buildUser(USER_ID, "닉네임")));

        // when
        PageResponse<AdminInquiryListItemResponse> response = adminService.getInquiries(InquiryType.ARTIST, InquiryStatus.PENDING, PAGEABLE);

        // then
        verify(inquiryRepository).findAllByTypeAndStatus(InquiryType.ARTIST, InquiryStatus.PENDING, PAGEABLE);
        assertThat(response.content()).hasSize(1);
    }

    @Test
    void should_map_user_nickname_correctly_when_inquiries_returned() {
        // given
        Inquiry inquiry = buildInquiry(InquiryType.ARTIST, InquiryStatus.PENDING, null);
        Page<Inquiry> page = new PageImpl<>(List.of(inquiry), PAGEABLE, 1);
        given(inquiryRepository.findAll(PAGEABLE)).willReturn(page);
        given(userRepository.findAllByIdIn(List.of(USER_ID))).willReturn(List.of(buildUser(USER_ID, "아이유팬")));

        // when
        PageResponse<AdminInquiryListItemResponse> response = adminService.getInquiries(null, null, PAGEABLE);

        // then
        assertThat(response.content().get(0).userNickname()).isEqualTo("아이유팬");
        assertThat(response.content().get(0).userId()).isEqualTo(USER_ID);
    }

    // -------------------------------------------------------------------------
    // getInquiryDetail
    // -------------------------------------------------------------------------

    @Test
    void should_return_inquiry_detail_when_valid_id_given() {
        // given
        Inquiry inquiry = buildInquiry(InquiryType.ARTIST, InquiryStatus.RESOLVED, "정보가 수정되었습니다.");
        User user = buildUser(USER_ID, "아이유팬");
        given(inquiryRepository.findById(INQUIRY_ID)).willReturn(Optional.of(inquiry));
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(user));

        // when
        AdminInquiryDetailResponse response = adminService.getInquiryDetail(INQUIRY_ID);

        // then
        assertThat(response.id()).isEqualTo(INQUIRY_ID);
        assertThat(response.type()).isEqualTo(InquiryType.ARTIST);
        assertThat(response.status()).isEqualTo(InquiryStatus.RESOLVED);
        assertThat(response.content()).isEqualTo("아티스트 이름이 잘못되어 있습니다.");
        assertThat(response.targetId()).isEqualTo(TARGET_ID);
        assertThat(response.userNickname()).isEqualTo("아이유팬");
        assertThat(response.resultMessage()).isEqualTo("정보가 수정되었습니다.");
        assertThat(response.rejectReason()).isNull();
        assertThat(response.createdAt()).isEqualTo("2025-08-20");
    }

    @Test
    void should_throw_inquiry_not_found_when_inquiry_id_does_not_exist() {
        // given
        given(inquiryRepository.findById(999L)).willReturn(Optional.empty());

        // when & then
        assertThatThrownBy(() -> adminService.getInquiryDetail(999L))
                .isInstanceOf(InquiryNotFoundException.class);
    }

    // -------------------------------------------------------------------------
    // updateInquiryStatus
    // -------------------------------------------------------------------------

    @Test
    void should_update_status_when_valid_id_and_request_given() {
        // given
        Inquiry inquiry = buildInquiry(InquiryType.ARTIST, InquiryStatus.PENDING, null);
        AdminInquiryStatusUpdateRequest request = new AdminInquiryStatusUpdateRequest(InquiryStatus.RESOLVED, "처리 완료");
        given(inquiryRepository.findById(INQUIRY_ID)).willReturn(Optional.of(inquiry));

        // when
        adminService.updateInquiryStatus(INQUIRY_ID, request);

        // then
        assertThat(inquiry.getStatus()).isEqualTo(InquiryStatus.RESOLVED);
        assertThat(inquiry.getAdminNote()).isEqualTo("처리 완료");
    }

    @Test
    void should_save_admin_note_when_status_is_rejected() {
        // given
        Inquiry inquiry = buildInquiry(InquiryType.ARTIST, InquiryStatus.PENDING, null);
        AdminInquiryStatusUpdateRequest request = new AdminInquiryStatusUpdateRequest(InquiryStatus.REJECTED, "정확한 정보입니다.");
        given(inquiryRepository.findById(INQUIRY_ID)).willReturn(Optional.of(inquiry));

        // when
        adminService.updateInquiryStatus(INQUIRY_ID, request);

        // then
        assertThat(inquiry.getStatus()).isEqualTo(InquiryStatus.REJECTED);
        assertThat(inquiry.getAdminNote()).isEqualTo("정확한 정보입니다.");
    }

    @Test
    void should_throw_inquiry_not_found_when_update_target_does_not_exist() {
        // given
        AdminInquiryStatusUpdateRequest request = new AdminInquiryStatusUpdateRequest(InquiryStatus.RESOLVED, null);
        given(inquiryRepository.findById(999L)).willReturn(Optional.empty());

        // when & then
        assertThatThrownBy(() -> adminService.updateInquiryStatus(999L, request))
                .isInstanceOf(InquiryNotFoundException.class);
    }

    @Test
    void should_throw_invalid_inquiry_status_when_status_is_pending() {
        // given
        AdminInquiryStatusUpdateRequest request = new AdminInquiryStatusUpdateRequest(InquiryStatus.PENDING, null);

        // when & then
        assertThatThrownBy(() -> adminService.updateInquiryStatus(INQUIRY_ID, request))
                .isInstanceOf(InvalidInquiryStatusException.class);
    }

    // -------------------------------------------------------------------------
    // getAdminConcert
    // -------------------------------------------------------------------------

    @Test
    void should_return_empty_image_urls_when_valid_id_given() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.UPCOMING);
        given(concertRepository.findById(CONCERT_ID)).willReturn(Optional.of(concert));
        given(concertArtistRepository.findByConcertId(CONCERT_ID)).willReturn(List.of());
        given(artistRepository.findAllById(List.of())).willReturn(List.of());
        given(concertBookingLinkRepository.findByConcertId(CONCERT_ID)).willReturn(List.of());

        // when
        AdminConcertDetailResponse response = adminService.getAdminConcert(CONCERT_ID);

        // then
        assertThat(response.imageUrls()).isEmpty();
    }

    @Test
    void should_throw_concert_not_found_when_get_admin_concert_with_invalid_id() {
        // given
        given(concertRepository.findById(999L)).willReturn(Optional.empty());

        // when & then
        assertThatThrownBy(() -> adminService.getAdminConcert(999L))
                .isInstanceOf(ConcertNotFoundException.class);
    }

    // -------------------------------------------------------------------------
    // createConcert
    // -------------------------------------------------------------------------

    private void givenSaveReturnsConcertWithId(Long id) {
        given(concertRepository.save(any(Concert.class))).willAnswer(invocation -> {
            Concert argument = invocation.getArgument(0);
            return Concert.builder()
                    .id(id)
                    .kopisId(argument.getKopisId())
                    .title(argument.getTitle())
                    .cast(argument.getCast())
                    .startDate(argument.getStartDate())
                    .endDate(argument.getEndDate())
                    .venueName(argument.getVenueName())
                    .posterUrl(argument.getPosterUrl())
                    .price(argument.getPrice())
                    .status(argument.getStatus())
                    .viewCount(argument.getViewCount())
                    .kopisUpdateDate(argument.getKopisUpdateDate())
                    .ticketOpenAt(argument.getTicketOpenAt())
                    .build();
        });
    }

    @Test
    void should_return_saved_concert_id_when_valid_request_given() {
        // given
        AdminConcertCreateRequest request = new AdminConcertCreateRequest(
                "아이유 콘서트", "아이유",
                LocalDate.now().plusDays(10), LocalDate.now().plusDays(12),
                "올림픽공원 체조경기장", null,
                null, "VIP 150,000원", null, null
        );
        givenSaveReturnsConcertWithId(CONCERT_ID);

        // when
        AdminConcertCreateResponse response = adminService.createConcert(ADMIN_ID, request);

        // then
        verify(concertRepository).save(any(Concert.class));
        assertThat(response.concertId()).isEqualTo(CONCERT_ID);
    }

    @Test
    void should_save_requester_id_as_created_by_when_concert_created() {
        // given
        AdminConcertCreateRequest request = new AdminConcertCreateRequest(
                "아이유 콘서트", "아이유",
                LocalDate.now().plusDays(10), LocalDate.now().plusDays(12),
                "올림픽공원 체조경기장", null,
                null, null, null, null
        );
        givenSaveReturnsConcertWithId(CONCERT_ID);

        // when
        adminService.createConcert(ADMIN_ID, request);

        // then
        ArgumentCaptor<Concert> captor = ArgumentCaptor.forClass(Concert.class);
        verify(concertRepository).save(captor.capture());
        assertThat(captor.getValue().getCreatedBy()).isEqualTo(ADMIN_ID);
    }

    @Test
    void should_throw_concert_already_exists_when_duplicate_title_and_period_given() {
        // given
        LocalDate startDate = LocalDate.now().plusDays(10);
        LocalDate endDate = LocalDate.now().plusDays(12);
        AdminConcertCreateRequest request = new AdminConcertCreateRequest(
                "아이유 콘서트", "아이유",
                startDate, endDate,
                "올림픽공원 체조경기장", null,
                null, null, null, null
        );
        given(concertRepository.existsByTitleAndStartDateAndEndDate("아이유 콘서트", startDate, endDate))
                .willReturn(true);

        // when & then
        assertThatThrownBy(() -> adminService.createConcert(ADMIN_ID, request))
                .isInstanceOf(ConcertAlreadyExistsException.class);
        verify(concertRepository, never()).save(any());
    }

    @Test
    void should_set_status_upcoming_when_start_date_is_in_the_future() {
        // given
        AdminConcertCreateRequest request = new AdminConcertCreateRequest(
                "아이유 콘서트", null,
                LocalDate.now().plusDays(10), LocalDate.now().plusDays(12),
                "올림픽공원 체조경기장", null,
                null, null, null, null
        );
        givenSaveReturnsConcertWithId(CONCERT_ID);

        // when
        adminService.createConcert(ADMIN_ID, request);

        // then
        ArgumentCaptor<Concert> captor = ArgumentCaptor.forClass(Concert.class);
        verify(concertRepository).save(captor.capture());
        Concert saved = captor.getValue();
        assertThat(saved.getStatus()).isEqualTo(ConcertStatus.UPCOMING);
        assertThat(saved.getViewCount()).isEqualTo(0L);
        assertThat(saved.getKopisId()).isNull();
    }

    @Test
    void should_save_booking_links_when_booking_links_given() {
        // given
        List<BookingLinkRequest> links = List.of(
                new BookingLinkRequest("인터파크", "https://interpark.com/ticket/1")
        );
        AdminConcertCreateRequest request = new AdminConcertCreateRequest(
                "아이유 콘서트", null,
                LocalDate.now().plusDays(10), LocalDate.now().plusDays(12),
                "올림픽공원 체조경기장", null,
                null, null, null, links
        );
        givenSaveReturnsConcertWithId(CONCERT_ID);

        // when
        adminService.createConcert(ADMIN_ID, request);

        // then
        verify(concertBookingLinkRepository).deleteByConcertId(CONCERT_ID);
        ArgumentCaptor<List<ConcertBookingLink>> captor = ArgumentCaptor.forClass(List.class);
        verify(concertBookingLinkRepository).saveAll(captor.capture());
        assertThat(captor.getValue()).hasSize(1);
        assertThat(captor.getValue().get(0).getName()).isEqualTo("인터파크");
    }

    @Test
    void should_not_touch_booking_links_when_booking_links_is_null_on_create() {
        // given
        AdminConcertCreateRequest request = new AdminConcertCreateRequest(
                "아이유 콘서트", null,
                LocalDate.now().plusDays(10), LocalDate.now().plusDays(12),
                "올림픽공원 체조경기장", null,
                null, null, null, null
        );
        givenSaveReturnsConcertWithId(CONCERT_ID);

        // when
        adminService.createConcert(ADMIN_ID, request);

        // then
        verify(concertBookingLinkRepository, never()).deleteByConcertId(any());
        verify(concertBookingLinkRepository, never()).saveAll(any());
    }



    // ----- 포스터 URL 규칙 · imageUrls deprecated (등록) -----

    private static final String POSTER_UPLOAD_URL = "https://img.comingg.com/concerts/posters/2026/12/new.jpg";

    private AdminConcertCreateRequest createRequestWithPoster(String posterUrl, List<String> imageUrls) {
        return new AdminConcertCreateRequest(
                "아이유 콘서트", null,
                LocalDate.now().plusDays(10), LocalDate.now().plusDays(12),
                "올림픽공원 체조경기장", posterUrl,
                imageUrls, null, null, null
        );
    }

    private AttachmentPlan posterPlan() {
        return new AttachmentPlan(ImageUploadTargetType.CONCERT_POSTER, List.of(7L), List.of(),
                ConcertPosterInvalidException::new);
    }

    @Test
    void should_attach_poster_upload_to_saved_concert_when_poster_upload_url_given_on_create() {
        // given
        AttachmentPlan plan = posterPlan();
        given(imageUploadAttachmentService.plan(eq(ImageUploadTargetType.CONCERT_POSTER), isNull(),
                eq(List.of(POSTER_UPLOAD_URL)), eq(UploadPurpose.CONCERT_POSTER), eq(ADMIN_ID), any())).willReturn(plan);
        givenSaveReturnsConcertWithId(CONCERT_ID);

        // when
        adminService.createConcert(ADMIN_ID, createRequestWithPoster(POSTER_UPLOAD_URL, null));

        // then
        ArgumentCaptor<Concert> captor = ArgumentCaptor.forClass(Concert.class);
        verify(concertRepository).save(captor.capture());
        assertThat(captor.getValue().getPosterUrl()).isEqualTo(POSTER_UPLOAD_URL);
        verify(imageUploadAttachmentService).apply(plan, CONCERT_ID);
    }

    @Test
    void should_save_without_poster_when_empty_poster_url_given_on_create() {
        // given
        givenSaveReturnsConcertWithId(CONCERT_ID);

        // when
        adminService.createConcert(ADMIN_ID, createRequestWithPoster("", null));

        // then
        ArgumentCaptor<Concert> captor = ArgumentCaptor.forClass(Concert.class);
        verify(concertRepository).save(captor.capture());
        assertThat(captor.getValue().getPosterUrl()).isNull();
        verifyNoInteractions(imageUploadAttachmentService);
    }

    @Test
    void should_throw_concert_poster_invalid_and_not_save_when_external_poster_url_given_on_create() {
        // given
        given(imageUploadAttachmentService.plan(any(), any(), any(), any(), any(), any()))
                .willThrow(new ConcertPosterInvalidException());

        // when & then
        assertThatThrownBy(() -> adminService.createConcert(ADMIN_ID,
                createRequestWithPoster("http://www.kopis.or.kr/upload/poster.jpg", null)))
                .isInstanceOf(ConcertPosterInvalidException.class)
                .hasMessage(ErrorCode.CONCERT_POSTER_INVALID.getMessage());
        verify(concertRepository, never()).save(any());
    }

    @Test
    void should_ignore_image_urls_when_image_urls_given_on_create() {
        // given
        givenSaveReturnsConcertWithId(CONCERT_ID);

        // when
        AdminConcertCreateResponse response = adminService.createConcert(ADMIN_ID,
                createRequestWithPoster(null, List.of("https://example.com/1.jpg")));

        // then
        assertThat(response.concertId()).isEqualTo(CONCERT_ID);
        verifyNoInteractions(imageUploadAttachmentService);
    }

    // -------------------------------------------------------------------------
    // updateConcert
    // -------------------------------------------------------------------------

    private static final Long CONCERT_ID = 1L;

    private Concert buildConcert(Long id, ConcertStatus status) {
        Concert concert = Concert.builder()
                .kopisId("PF123456")
                .title("아이유 콘서트")
                .cast("아이유")
                .startDate(LocalDate.of(2025, 9, 1))
                .endDate(LocalDate.of(2025, 9, 30))
                .venueName("올림픽공원 체조경기장")
                .posterUrl("https://example.com/poster.jpg")
                .price("VIP 150,000원")
                .status(status)
                .viewCount(0L)
                .kopisUpdateDate(LocalDate.of(2025, 9, 1))
                .build();
        ReflectionTestUtils.setField(concert, "id", id);
        return concert;
    }

    @Test
    void should_update_concert_fields_when_update_request_given() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.UPCOMING);
        AdminConcertUpdateRequest request = new AdminConcertUpdateRequest(
                "아이유 앙코르 콘서트", null,
                LocalDate.of(2025, 10, 1), LocalDate.of(2025, 10, 31),
                null, null, null, "R석 100,000원", null, null
        );
        given(concertRepository.findById(CONCERT_ID)).willReturn(Optional.of(concert));

        // when
        adminService.updateConcert(ADMIN_ID, CONCERT_ID, request);

        // then
        assertThat(concert.getTitle()).isEqualTo("아이유 앙코르 콘서트");
        assertThat(concert.getStartDate()).isEqualTo(LocalDate.of(2025, 10, 1));
        assertThat(concert.getPrice()).isEqualTo("R석 100,000원");
    }

    @Test
    void should_replace_booking_links_when_booking_links_given() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.UPCOMING);
        List<BookingLinkRequest> links = List.of(
                new BookingLinkRequest("인터파크", "https://interpark.com/ticket/1"),
                new BookingLinkRequest("YES24", "https://yes24.com/ticket/1")
        );
        AdminConcertUpdateRequest request = new AdminConcertUpdateRequest(
                null, null, null, null, null, null, null, null, null, links
        );
        given(concertRepository.findById(CONCERT_ID)).willReturn(Optional.of(concert));

        // when
        adminService.updateConcert(ADMIN_ID, CONCERT_ID, request);

        // then
        verify(concertBookingLinkRepository).deleteByConcertId(CONCERT_ID);
        ArgumentCaptor<List<ConcertBookingLink>> captor = ArgumentCaptor.forClass(List.class);
        verify(concertBookingLinkRepository).saveAll(captor.capture());
        assertThat(captor.getValue()).hasSize(2);
        assertThat(captor.getValue().get(0).getName()).isEqualTo("인터파크");
        assertThat(captor.getValue().get(1).getName()).isEqualTo("YES24");
    }

    @Test
    void should_not_touch_booking_links_when_booking_links_is_null() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.UPCOMING);
        AdminConcertUpdateRequest request = new AdminConcertUpdateRequest(
                "새 제목", null, null, null, null, null, null, null, null, null
        );
        given(concertRepository.findById(CONCERT_ID)).willReturn(Optional.of(concert));

        // when
        adminService.updateConcert(ADMIN_ID, CONCERT_ID, request);

        // then
        verify(concertBookingLinkRepository, never()).deleteByConcertId(any());
        verify(concertBookingLinkRepository, never()).saveAll(any());
    }




    // ----- 포스터 URL 규칙 · imageUrls deprecated (수정) -----

    private AdminConcertUpdateRequest updateRequestWithPoster(String posterUrl, List<String> imageUrls) {
        return new AdminConcertUpdateRequest(null, null, null, null, null, posterUrl, imageUrls, null, null, null);
    }

    @Test
    void should_keep_poster_when_poster_url_is_null_on_update() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.UPCOMING);
        given(concertRepository.findById(CONCERT_ID)).willReturn(Optional.of(concert));

        // when
        adminService.updateConcert(ADMIN_ID, CONCERT_ID, updateRequestWithPoster(null, List.of("https://example.com/1.jpg")));

        // then
        assertThat(concert.getPosterUrl()).isEqualTo("https://example.com/poster.jpg");
        verifyNoInteractions(imageUploadAttachmentService);
    }

    @Test
    void should_keep_external_poster_when_same_url_as_stored_given_on_update() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.UPCOMING);
        given(concertRepository.findById(CONCERT_ID)).willReturn(Optional.of(concert));

        // when
        adminService.updateConcert(ADMIN_ID, CONCERT_ID, updateRequestWithPoster("https://example.com/poster.jpg", null));

        // then
        assertThat(concert.getPosterUrl()).isEqualTo("https://example.com/poster.jpg");
        verifyNoInteractions(imageUploadAttachmentService);
    }

    @Test
    void should_attach_new_poster_and_release_previous_when_poster_upload_url_given_on_update() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.UPCOMING);
        String dataPosterUrl = "https://img.comingg.com/concerts/posters/data/1/old.jpg";
        concert.changePoster(dataPosterUrl);
        given(concertRepository.findById(CONCERT_ID)).willReturn(Optional.of(concert));
        AttachmentPlan plan = posterPlan();
        given(imageUploadAttachmentService.plan(eq(ImageUploadTargetType.CONCERT_POSTER), eq(CONCERT_ID),
                eq(List.of(POSTER_UPLOAD_URL)), eq(UploadPurpose.CONCERT_POSTER), eq(ADMIN_ID), any())).willReturn(plan);

        // when
        adminService.updateConcert(ADMIN_ID, CONCERT_ID, updateRequestWithPoster(POSTER_UPLOAD_URL, null));

        // then
        verify(imageUploadAttachmentService).apply(plan, CONCERT_ID);
        verify(imageUploadAttachmentService).releaseUnrecorded(dataPosterUrl, "concerts/posters/");
        assertThat(concert.getPosterUrl()).isEqualTo(POSTER_UPLOAD_URL);
    }

    @Test
    void should_delete_poster_and_release_previous_when_empty_poster_url_given_on_update() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.UPCOMING);
        given(concertRepository.findById(CONCERT_ID)).willReturn(Optional.of(concert));
        AttachmentPlan plan = new AttachmentPlan(ImageUploadTargetType.CONCERT_POSTER, List.of(), List.of(),
                ConcertPosterInvalidException::new);
        given(imageUploadAttachmentService.plan(eq(ImageUploadTargetType.CONCERT_POSTER), eq(CONCERT_ID),
                eq(List.of()), eq(UploadPurpose.CONCERT_POSTER), eq(ADMIN_ID), any())).willReturn(plan);

        // when
        adminService.updateConcert(ADMIN_ID, CONCERT_ID, updateRequestWithPoster("", null));

        // then
        verify(imageUploadAttachmentService).apply(plan, CONCERT_ID);
        verify(imageUploadAttachmentService).releaseUnrecorded("https://example.com/poster.jpg", "concerts/posters/");
        assertThat(concert.getPosterUrl()).isNull();
    }

    @Test
    void should_throw_concert_poster_invalid_and_keep_poster_when_external_url_given_on_update() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.UPCOMING);
        given(concertRepository.findById(CONCERT_ID)).willReturn(Optional.of(concert));
        given(imageUploadAttachmentService.plan(any(), any(), any(), any(), any(), any()))
                .willThrow(new ConcertPosterInvalidException());

        // when & then
        assertThatThrownBy(() -> adminService.updateConcert(ADMIN_ID, CONCERT_ID,
                updateRequestWithPoster("https://ticket.example.com/other.jpg", null)))
                .isInstanceOf(ConcertPosterInvalidException.class);
        assertThat(concert.getPosterUrl()).isEqualTo("https://example.com/poster.jpg");
    }

    @Test
    void should_update_ticket_open_at_when_ticket_open_at_given() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.UPCOMING);
        LocalDateTime ticketOpenAt = LocalDateTime.of(2025, 8, 1, 10, 0);
        AdminConcertUpdateRequest request = new AdminConcertUpdateRequest(
                null, null, null, null, null, null, null, null, ticketOpenAt, null
        );
        given(concertRepository.findById(CONCERT_ID)).willReturn(Optional.of(concert));

        // when
        adminService.updateConcert(ADMIN_ID, CONCERT_ID, request);

        // then
        assertThat(concert.getTicketOpenAt()).isEqualTo(ticketOpenAt);
    }

    @Test
    void should_clear_ticket_open_at_when_null_given() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.UPCOMING);
        ReflectionTestUtils.setField(concert, "ticketOpenAt", LocalDateTime.of(2025, 8, 1, 10, 0));
        AdminConcertUpdateRequest request = new AdminConcertUpdateRequest(
                null, null, null, null, null, null, null, null, null, null
        );
        given(concertRepository.findById(CONCERT_ID)).willReturn(Optional.of(concert));

        // when
        adminService.updateConcert(ADMIN_ID, CONCERT_ID, request);

        // then
        assertThat(concert.getTicketOpenAt()).isNull();
    }

    @Test
    void should_throw_concert_not_found_when_update_target_does_not_exist() {
        // given
        AdminConcertUpdateRequest request = new AdminConcertUpdateRequest(
                "새 제목", null, null, null, null, null, null, null, null, null
        );
        given(concertRepository.findById(999L)).willReturn(Optional.empty());

        // when & then
        assertThatThrownBy(() -> adminService.updateConcert(ADMIN_ID, 999L, request))
                .isInstanceOf(ConcertNotFoundException.class);
    }

    // -------------------------------------------------------------------------
    // forceChangeConcertState
    // -------------------------------------------------------------------------

    @Test
    void should_change_status_when_valid_request_given() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.UPCOMING);
        AdminConcertStateUpdateRequest request = new AdminConcertStateUpdateRequest(
                ConcertStatus.CANCELLED, "공연 취소"
        );
        given(concertRepository.findById(CONCERT_ID)).willReturn(Optional.of(concert));

        // when
        adminService.forceChangeConcertState(CONCERT_ID, request);

        // then
        assertThat(concert.getStatus()).isEqualTo(ConcertStatus.CANCELLED);
    }

    @Test
    void should_set_is_coming_false_when_only_active_concert_is_cancelled() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.UPCOMING);
        Artist artist = Artist.builder().id(ARTIST_ID).mbid("mbid-1").name("AKASAKI").isComing(true).build();
        AdminConcertStateUpdateRequest request = new AdminConcertStateUpdateRequest(ConcertStatus.CANCELLED, "공연 취소");
        given(concertRepository.findById(CONCERT_ID)).willReturn(Optional.of(concert));
        given(concertArtistRepository.findByConcertId(CONCERT_ID)).willReturn(List.of(
                ConcertArtist.builder().concertId(CONCERT_ID).artistId(ARTIST_ID).build()));
        given(artistRepository.findAllById(List.of(ARTIST_ID))).willReturn(List.of(artist));
        given(concertRepository.existsActiveByArtistId(ARTIST_ID, List.of(ConcertStatus.UPCOMING, ConcertStatus.ONGOING)))
                .willReturn(false);

        // when
        adminService.forceChangeConcertState(CONCERT_ID, request);

        // then
        assertThat(artist.isComing()).isFalse();
    }

    @Test
    void should_keep_is_coming_true_when_cancelled_artist_has_other_active_concert() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.ONGOING);
        Artist artist = Artist.builder().id(ARTIST_ID).mbid("mbid-1").name("AKASAKI").isComing(true).build();
        AdminConcertStateUpdateRequest request = new AdminConcertStateUpdateRequest(ConcertStatus.CANCELLED, "공연 취소");
        given(concertRepository.findById(CONCERT_ID)).willReturn(Optional.of(concert));
        given(concertArtistRepository.findByConcertId(CONCERT_ID)).willReturn(List.of(
                ConcertArtist.builder().concertId(CONCERT_ID).artistId(ARTIST_ID).build()));
        given(artistRepository.findAllById(List.of(ARTIST_ID))).willReturn(List.of(artist));
        given(concertRepository.existsActiveByArtistId(ARTIST_ID, List.of(ConcertStatus.UPCOMING, ConcertStatus.ONGOING)))
                .willReturn(true);

        // when
        adminService.forceChangeConcertState(CONCERT_ID, request);

        // then
        assertThat(artist.isComing()).isTrue();
    }

    @Test
    void should_not_recalculate_is_coming_when_neither_previous_nor_new_status_is_active() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.ENDED);
        AdminConcertStateUpdateRequest request = new AdminConcertStateUpdateRequest(ConcertStatus.CANCELLED, "공연 취소");
        given(concertRepository.findById(CONCERT_ID)).willReturn(Optional.of(concert));

        // when
        adminService.forceChangeConcertState(CONCERT_ID, request);

        // then
        verify(concertArtistRepository, never()).findByConcertId(any());
    }

    @Test
    void should_throw_concert_not_found_when_state_change_target_does_not_exist() {
        // given
        AdminConcertStateUpdateRequest request = new AdminConcertStateUpdateRequest(
                ConcertStatus.CANCELLED, null
        );
        given(concertRepository.findById(999L)).willReturn(Optional.empty());

        // when & then
        assertThatThrownBy(() -> adminService.forceChangeConcertState(999L, request))
                .isInstanceOf(ConcertNotFoundException.class);
    }

    // -------------------------------------------------------------------------
    // getPendingConcerts
    // -------------------------------------------------------------------------

    @Test
    void should_return_pending_concerts_with_candidates_when_pending_concerts_exist() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.PENDING);
        Page<Concert> page = new PageImpl<>(List.of(concert), PAGEABLE, 1);
        Artist artist = Artist.builder().id(ARTIST_ID).mbid("mbid-1").name("YOASOBI").isComing(false).build();
        ConcertArtistCandidate candidate = ConcertArtistCandidate.builder()
                .id(1L).concertId(CONCERT_ID).artistId(ARTIST_ID).build();

        given(concertRepository.findByStatus(ConcertStatus.PENDING, PAGEABLE)).willReturn(page);
        given(concertArtistCandidateRepository.findByConcertIdIn(List.of(CONCERT_ID))).willReturn(List.of(candidate));
        given(artistRepository.findAllById(List.of(ARTIST_ID))).willReturn(List.of(artist));
        given(concertBookingLinkRepository.findByConcertIdIn(List.of(CONCERT_ID))).willReturn(List.of());

        // when
        PageResponse<AdminPendingConcertResponse> response = adminService.getPendingConcerts(PAGEABLE);

        // then
        assertThat(response.content()).hasSize(1);
        assertThat(response.content().get(0).id()).isEqualTo(CONCERT_ID);
        assertThat(response.content().get(0).candidates()).hasSize(1);
        assertThat(response.content().get(0).candidates().get(0).artistId()).isEqualTo(ARTIST_ID);
        assertThat(response.content().get(0).candidates().get(0).name()).isEqualTo("YOASOBI");
        assertThat(response.content().get(0).bookingLinks()).isEmpty();
    }

    @Test
    void should_return_booking_links_when_pending_concert_has_booking_links() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.PENDING);
        Page<Concert> page = new PageImpl<>(List.of(concert), PAGEABLE, 1);
        ConcertBookingLink link = ConcertBookingLink.builder()
                .concertId(CONCERT_ID).name("인터파크").url("https://interpark.com").build();

        given(concertRepository.findByStatus(ConcertStatus.PENDING, PAGEABLE)).willReturn(page);
        given(concertArtistCandidateRepository.findByConcertIdIn(List.of(CONCERT_ID))).willReturn(List.of());
        given(artistRepository.findAllById(List.of())).willReturn(List.of());
        given(concertBookingLinkRepository.findByConcertIdIn(List.of(CONCERT_ID))).willReturn(List.of(link));

        // when
        PageResponse<AdminPendingConcertResponse> response = adminService.getPendingConcerts(PAGEABLE);

        // then
        assertThat(response.content().get(0).bookingLinks()).hasSize(1);
        assertThat(response.content().get(0).bookingLinks().get(0).name()).isEqualTo("인터파크");
        assertThat(response.content().get(0).bookingLinks().get(0).url()).isEqualTo("https://interpark.com");
    }

    @Test
    void should_return_empty_candidate_list_when_concert_has_no_candidates() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.PENDING);
        Page<Concert> page = new PageImpl<>(List.of(concert), PAGEABLE, 1);

        given(concertRepository.findByStatus(ConcertStatus.PENDING, PAGEABLE)).willReturn(page);
        given(concertArtistCandidateRepository.findByConcertIdIn(List.of(CONCERT_ID))).willReturn(List.of());
        given(artistRepository.findAllById(List.of())).willReturn(List.of());
        given(concertBookingLinkRepository.findByConcertIdIn(List.of(CONCERT_ID))).willReturn(List.of());

        // when
        PageResponse<AdminPendingConcertResponse> response = adminService.getPendingConcerts(PAGEABLE);

        // then
        assertThat(response.content()).hasSize(1);
        assertThat(response.content().get(0).candidates()).isEmpty();
        assertThat(response.content().get(0).bookingLinks()).isEmpty();
    }

    @Test
    void should_return_empty_page_when_no_pending_concerts_exist() {
        // given
        Page<Concert> emptyPage = new PageImpl<>(List.of(), PAGEABLE, 0);
        given(concertRepository.findByStatus(ConcertStatus.PENDING, PAGEABLE)).willReturn(emptyPage);

        // when
        PageResponse<AdminPendingConcertResponse> response = adminService.getPendingConcerts(PAGEABLE);

        // then
        assertThat(response.content()).isEmpty();
        assertThat(response.totalElements()).isZero();
    }

    // -------------------------------------------------------------------------
    // approveConcert
    // -------------------------------------------------------------------------

    @Test
    void should_move_candidates_to_concert_artist_and_set_status_when_approved() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.PENDING);
        ReflectionTestUtils.setField(concert, "startDate", LocalDate.now().plusDays(10));
        ReflectionTestUtils.setField(concert, "endDate", LocalDate.now().plusDays(12));
        Artist artist = Artist.builder().id(ARTIST_ID).mbid("mbid-1").name("YOASOBI").isComing(false).build();
        ConcertArtistCandidate candidate = ConcertArtistCandidate.builder()
                .id(1L).concertId(CONCERT_ID).artistId(ARTIST_ID).build();

        given(concertRepository.findById(CONCERT_ID)).willReturn(Optional.of(concert));
        given(concertArtistCandidateRepository.findByConcertId(CONCERT_ID)).willReturn(List.of(candidate));
        given(artistRepository.findAllById(List.of(ARTIST_ID))).willReturn(List.of(artist));
        given(concertRepository.existsActiveByArtistId(eq(ARTIST_ID), any())).willReturn(true);

        // when
        adminService.approveConcert(CONCERT_ID, null);

        // then
        verify(concertArtistRepository).saveAll(any());
        verify(concertArtistCandidateRepository).deleteByConcertId(CONCERT_ID);
        assertThat(concert.getStatus()).isEqualTo(ConcertStatus.UPCOMING);
        assertThat(artist.isComing()).isTrue();
    }

    @Test
    void should_set_status_ended_when_approved_concert_dates_are_in_the_past() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.PENDING);
        ReflectionTestUtils.setField(concert, "startDate", LocalDate.now().minusDays(5));
        ReflectionTestUtils.setField(concert, "endDate", LocalDate.now().minusDays(3));
        ConcertArtistCandidate candidate = ConcertArtistCandidate.builder()
                .id(1L).concertId(CONCERT_ID).artistId(ARTIST_ID).build();
        Artist artist = Artist.builder().id(ARTIST_ID).mbid("mbid-1").name("YOASOBI").isComing(false).build();

        given(concertRepository.findById(CONCERT_ID)).willReturn(Optional.of(concert));
        given(concertArtistCandidateRepository.findByConcertId(CONCERT_ID)).willReturn(List.of(candidate));
        given(artistRepository.findAllById(List.of(ARTIST_ID))).willReturn(List.of(artist));
        given(concertRepository.existsActiveByArtistId(eq(ARTIST_ID), any())).willReturn(false);

        // when
        adminService.approveConcert(CONCERT_ID, null);

        // then
        assertThat(concert.getStatus()).isEqualTo(ConcertStatus.ENDED);
        assertThat(artist.isComing()).isFalse();
    }

    @Test
    void should_throw_concert_not_pending_when_approving_non_pending_concert() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.UPCOMING);
        given(concertRepository.findById(CONCERT_ID)).willReturn(Optional.of(concert));

        // when & then
        assertThatThrownBy(() -> adminService.approveConcert(CONCERT_ID, null))
                .isInstanceOf(ConcertNotPendingException.class);
    }

    @Test
    void should_set_ticket_open_at_when_approve_request_has_ticket_open_at() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.PENDING);
        ReflectionTestUtils.setField(concert, "startDate", LocalDate.now().plusDays(10));
        ReflectionTestUtils.setField(concert, "endDate", LocalDate.now().plusDays(12));
        LocalDateTime ticketOpenAt = LocalDateTime.of(2026, 7, 1, 10, 0);
        AdminConcertApproveRequest request = new AdminConcertApproveRequest(ticketOpenAt, null);
        ConcertArtistCandidate candidate = ConcertArtistCandidate.builder()
                .id(1L).concertId(CONCERT_ID).artistId(ARTIST_ID).build();
        Artist artist = Artist.builder().id(ARTIST_ID).mbid("mbid-1").name("YOASOBI").isComing(false).build();

        given(concertRepository.findById(CONCERT_ID)).willReturn(Optional.of(concert));
        given(concertArtistCandidateRepository.findByConcertId(CONCERT_ID)).willReturn(List.of(candidate));
        given(artistRepository.findAllById(List.of(ARTIST_ID))).willReturn(List.of(artist));
        given(concertRepository.existsActiveByArtistId(eq(ARTIST_ID), any())).willReturn(true);

        // when
        adminService.approveConcert(CONCERT_ID, request);

        // then
        assertThat(concert.getTicketOpenAt()).isEqualTo(ticketOpenAt);
    }

    @Test
    void should_save_booking_links_when_approve_request_has_booking_links() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.PENDING);
        ReflectionTestUtils.setField(concert, "startDate", LocalDate.now().plusDays(10));
        ReflectionTestUtils.setField(concert, "endDate", LocalDate.now().plusDays(12));
        AdminConcertApproveRequest request = new AdminConcertApproveRequest(
                null,
                List.of(new BookingLinkRequest("인터파크", "https://interpark.com"))
        );
        ConcertArtistCandidate candidate = ConcertArtistCandidate.builder()
                .id(1L).concertId(CONCERT_ID).artistId(ARTIST_ID).build();
        Artist artist = Artist.builder().id(ARTIST_ID).mbid("mbid-1").name("YOASOBI").isComing(false).build();

        given(concertRepository.findById(CONCERT_ID)).willReturn(Optional.of(concert));
        given(concertArtistCandidateRepository.findByConcertId(CONCERT_ID)).willReturn(List.of(candidate));
        given(artistRepository.findAllById(List.of(ARTIST_ID))).willReturn(List.of(artist));
        given(concertRepository.existsActiveByArtistId(eq(ARTIST_ID), any())).willReturn(true);

        // when
        adminService.approveConcert(CONCERT_ID, request);

        // then
        verify(concertBookingLinkRepository).saveAll(any());
    }

    @Test
    void should_not_save_booking_links_when_approve_request_is_null() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.PENDING);
        ReflectionTestUtils.setField(concert, "startDate", LocalDate.now().plusDays(10));
        ReflectionTestUtils.setField(concert, "endDate", LocalDate.now().plusDays(12));
        ConcertArtistCandidate candidate = ConcertArtistCandidate.builder()
                .id(1L).concertId(CONCERT_ID).artistId(ARTIST_ID).build();
        Artist artist = Artist.builder().id(ARTIST_ID).mbid("mbid-1").name("YOASOBI").isComing(false).build();

        given(concertRepository.findById(CONCERT_ID)).willReturn(Optional.of(concert));
        given(concertArtistCandidateRepository.findByConcertId(CONCERT_ID)).willReturn(List.of(candidate));
        given(artistRepository.findAllById(List.of(ARTIST_ID))).willReturn(List.of(artist));
        given(concertRepository.existsActiveByArtistId(eq(ARTIST_ID), any())).willReturn(true);

        // when
        adminService.approveConcert(CONCERT_ID, null);

        // then
        verify(concertBookingLinkRepository, never()).saveAll(any());
        assertThat(concert.getTicketOpenAt()).isNull();
    }

    // -------------------------------------------------------------------------
    // rejectConcert
    // -------------------------------------------------------------------------

    @Test
    void should_set_status_excluded_and_delete_candidates_when_rejected() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.PENDING);
        given(concertRepository.findById(CONCERT_ID)).willReturn(Optional.of(concert));

        // when
        adminService.rejectConcert(CONCERT_ID);

        // then
        assertThat(concert.getStatus()).isEqualTo(ConcertStatus.EXCLUDED);
        verify(concertArtistCandidateRepository).deleteByConcertId(CONCERT_ID);
        verify(concertArtistRepository).deleteByConcertId(CONCERT_ID);
    }

    @Test
    void should_throw_concert_not_pending_when_rejecting_non_pending_concert() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.UPCOMING);
        given(concertRepository.findById(CONCERT_ID)).willReturn(Optional.of(concert));

        // when & then
        assertThatThrownBy(() -> adminService.rejectConcert(CONCERT_ID))
                .isInstanceOf(ConcertNotPendingException.class);
    }

    // -------------------------------------------------------------------------
    // assignCandidateToConcert
    // -------------------------------------------------------------------------

    @Test
    void should_save_candidate_when_concert_is_pending() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.PENDING);
        given(concertRepository.findById(CONCERT_ID)).willReturn(Optional.of(concert));
        given(artistRepository.existsById(ARTIST_ID)).willReturn(true);
        given(concertArtistCandidateRepository.existsByConcertIdAndArtistId(CONCERT_ID, ARTIST_ID)).willReturn(false);

        // when
        adminService.assignCandidateToConcert(CONCERT_ID, ARTIST_ID);

        // then
        verify(concertArtistCandidateRepository).save(any());
    }

    @Test
    void should_throw_concert_not_pending_when_assign_candidate_to_non_pending_concert() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.UPCOMING);
        given(concertRepository.findById(CONCERT_ID)).willReturn(Optional.of(concert));

        // when & then
        assertThatThrownBy(() -> adminService.assignCandidateToConcert(CONCERT_ID, ARTIST_ID))
                .isInstanceOf(ConcertNotPendingException.class);
        verify(concertArtistCandidateRepository, never()).save(any());
    }

    @Test
    void should_throw_artist_not_found_when_assign_candidate_with_invalid_artist() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.PENDING);
        given(concertRepository.findById(CONCERT_ID)).willReturn(Optional.of(concert));
        given(artistRepository.existsById(ARTIST_ID)).willReturn(false);

        // when & then
        assertThatThrownBy(() -> adminService.assignCandidateToConcert(CONCERT_ID, ARTIST_ID))
                .isInstanceOf(ArtistNotFoundException.class);
        verify(concertArtistCandidateRepository, never()).save(any());
    }

    @Test
    void should_throw_concert_artist_already_exists_when_candidate_already_mapped() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.PENDING);
        given(concertRepository.findById(CONCERT_ID)).willReturn(Optional.of(concert));
        given(artistRepository.existsById(ARTIST_ID)).willReturn(true);
        given(concertArtistCandidateRepository.existsByConcertIdAndArtistId(CONCERT_ID, ARTIST_ID)).willReturn(true);

        // when & then
        assertThatThrownBy(() -> adminService.assignCandidateToConcert(CONCERT_ID, ARTIST_ID))
                .isInstanceOf(ConcertArtistAlreadyExistsException.class);
        verify(concertArtistCandidateRepository, never()).save(any());
    }

    // -------------------------------------------------------------------------
    // removeCandidateFromConcert
    // -------------------------------------------------------------------------

    @Test
    void should_delete_candidate_when_concert_is_pending() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.PENDING);
        ConcertArtistCandidate candidate = ConcertArtistCandidate.builder()
                .concertId(CONCERT_ID).artistId(ARTIST_ID).build();
        given(concertRepository.findById(CONCERT_ID)).willReturn(Optional.of(concert));
        given(artistRepository.existsById(ARTIST_ID)).willReturn(true);
        given(concertArtistCandidateRepository.findByConcertIdAndArtistId(CONCERT_ID, ARTIST_ID))
                .willReturn(Optional.of(candidate));

        // when
        adminService.removeCandidateFromConcert(CONCERT_ID, ARTIST_ID);

        // then
        verify(concertArtistCandidateRepository).delete(candidate);
    }

    @Test
    void should_throw_concert_not_pending_when_remove_candidate_from_non_pending_concert() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.UPCOMING);
        given(concertRepository.findById(CONCERT_ID)).willReturn(Optional.of(concert));

        // when & then
        assertThatThrownBy(() -> adminService.removeCandidateFromConcert(CONCERT_ID, ARTIST_ID))
                .isInstanceOf(ConcertNotPendingException.class);
        verify(concertArtistCandidateRepository, never()).delete(any());
    }

    @Test
    void should_throw_artist_not_found_when_remove_candidate_with_invalid_artist() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.PENDING);
        given(concertRepository.findById(CONCERT_ID)).willReturn(Optional.of(concert));
        given(artistRepository.existsById(ARTIST_ID)).willReturn(false);

        // when & then
        assertThatThrownBy(() -> adminService.removeCandidateFromConcert(CONCERT_ID, ARTIST_ID))
                .isInstanceOf(ArtistNotFoundException.class);
        verify(concertArtistCandidateRepository, never()).delete(any());
    }

    @Test
    void should_throw_concert_artist_not_found_when_candidate_not_mapped() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.PENDING);
        given(concertRepository.findById(CONCERT_ID)).willReturn(Optional.of(concert));
        given(artistRepository.existsById(ARTIST_ID)).willReturn(true);
        given(concertArtistCandidateRepository.findByConcertIdAndArtistId(CONCERT_ID, ARTIST_ID))
                .willReturn(Optional.empty());

        // when & then
        assertThatThrownBy(() -> adminService.removeCandidateFromConcert(CONCERT_ID, ARTIST_ID))
                .isInstanceOf(ConcertArtistNotFoundException.class);
        verify(concertArtistCandidateRepository, never()).delete(any());
    }

    // -------------------------------------------------------------------------
    // assignArtistToConcert
    // -------------------------------------------------------------------------

    @Test
    void should_save_concert_artist_and_set_is_coming_true_when_concert_is_upcoming() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.UPCOMING);
        Artist artist = Artist.builder().id(ARTIST_ID).mbid("mbid-1").name("YOASOBI").isComing(false).build();

        given(concertRepository.findById(CONCERT_ID)).willReturn(Optional.of(concert));
        given(artistRepository.findById(ARTIST_ID)).willReturn(Optional.of(artist));
        given(concertArtistRepository.existsByConcertIdAndArtistId(CONCERT_ID, ARTIST_ID)).willReturn(false);

        // when
        adminService.assignArtistToConcert(CONCERT_ID, ARTIST_ID);

        // then
        verify(concertArtistRepository).save(any());
        assertThat(artist.isComing()).isTrue();
    }

    @Test
    void should_not_update_is_coming_when_concert_is_ended() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.ENDED);
        Artist artist = Artist.builder().id(ARTIST_ID).mbid("mbid-1").name("YOASOBI").isComing(false).build();

        given(concertRepository.findById(CONCERT_ID)).willReturn(Optional.of(concert));
        given(artistRepository.findById(ARTIST_ID)).willReturn(Optional.of(artist));
        given(concertArtistRepository.existsByConcertIdAndArtistId(CONCERT_ID, ARTIST_ID)).willReturn(false);

        // when
        adminService.assignArtistToConcert(CONCERT_ID, ARTIST_ID);

        // then
        verify(concertArtistRepository).save(any());
        assertThat(artist.isComing()).isFalse();
    }

    @Test
    void should_throw_concert_artist_already_exists_when_mapping_already_exists() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.UPCOMING);
        Artist artist = Artist.builder().id(ARTIST_ID).mbid("mbid-1").name("YOASOBI").isComing(true).build();

        given(concertRepository.findById(CONCERT_ID)).willReturn(Optional.of(concert));
        given(artistRepository.findById(ARTIST_ID)).willReturn(Optional.of(artist));
        given(concertArtistRepository.existsByConcertIdAndArtistId(CONCERT_ID, ARTIST_ID)).willReturn(true);

        // when & then
        assertThatThrownBy(() -> adminService.assignArtistToConcert(CONCERT_ID, ARTIST_ID))
                .isInstanceOf(ConcertArtistAlreadyExistsException.class);
        verify(concertArtistRepository, never()).save(any());
    }

    @Test
    void should_throw_concert_is_pending_when_assign_artist_to_pending_concert() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.PENDING);
        given(concertRepository.findById(CONCERT_ID)).willReturn(Optional.of(concert));

        // when & then
        assertThatThrownBy(() -> adminService.assignArtistToConcert(CONCERT_ID, ARTIST_ID))
                .isInstanceOf(ConcertIsPendingException.class);
        verify(concertArtistRepository, never()).save(any());
    }

    @Test
    void should_throw_concert_is_pending_when_remove_artist_from_pending_concert() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.PENDING);
        given(concertRepository.findById(CONCERT_ID)).willReturn(Optional.of(concert));

        // when & then
        assertThatThrownBy(() -> adminService.removeArtistFromConcert(CONCERT_ID, ARTIST_ID))
                .isInstanceOf(ConcertIsPendingException.class);
        verify(concertArtistRepository, never()).delete(any());
    }

    // -------------------------------------------------------------------------
    // searchArtists
    // -------------------------------------------------------------------------

    @Test
    void should_return_artist_candidates_when_name_given() {
        // given
        List<DataArtistSearchResult> results = List.of(
                new DataArtistSearchResult("mbid-1", "IU", "KR", "Person", "https://musicbrainz.org/artist/mbid-1"),
                new DataArtistSearchResult("mbid-2", "IU (instrumental)", "JP", null, null)
        );
        given(dataPipelineClient.searchArtists("IU")).willReturn(results);

        // when
        List<DataArtistSearchResult> response = adminService.searchArtists("IU");

        // then
        assertThat(response).hasSize(2);
        assertThat(response.get(0).mbid()).isEqualTo("mbid-1");
        assertThat(response.get(0).name()).isEqualTo("IU");
        assertThat(response.get(0).country()).isEqualTo("KR");
        assertThat(response.get(0).type()).isEqualTo("Person");
        assertThat(response.get(1).type()).isNull();
    }

    @Test
    void should_return_empty_list_when_no_artists_match() {
        // given
        given(dataPipelineClient.searchArtists("존재하지않는아티스트")).willReturn(List.of());

        // when
        List<DataArtistSearchResult> response = adminService.searchArtists("존재하지않는아티스트");

        // then
        assertThat(response).isEmpty();
    }

    // -------------------------------------------------------------------------
    // searchConcerts
    // -------------------------------------------------------------------------

    @Test
    void should_return_concert_candidates_when_title_given() {
        // given
        List<DataConcertSearchResult> results = List.of(
                new DataConcertSearchResult("PF001", "아이유 콘서트", LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 2), "올림픽공원 체조경기장", "https://kopis.or.kr/PF001"),
                new DataConcertSearchResult("PF002", "아이유 콘서트 앙코르", LocalDate.of(2026, 4, 5), LocalDate.of(2026, 4, 6), "KSPO DOME", "https://kopis.or.kr/PF002")
        );
        given(dataPipelineClient.searchConcerts("아이유")).willReturn(results);

        // when
        List<DataConcertSearchResult> response = adminService.searchConcerts("아이유");

        // then
        assertThat(response).hasSize(2);
        assertThat(response.get(0).kopisId()).isEqualTo("PF001");
        assertThat(response.get(0).title()).isEqualTo("아이유 콘서트");
        assertThat(response.get(0).startDate()).isEqualTo(LocalDate.of(2026, 3, 1));
        assertThat(response.get(0).venue()).isEqualTo("올림픽공원 체조경기장");
    }

    @Test
    void should_return_empty_list_when_no_concerts_match() {
        // given
        given(dataPipelineClient.searchConcerts("존재하지않는공연")).willReturn(List.of());

        // when
        List<DataConcertSearchResult> response = adminService.searchConcerts("존재하지않는공연");

        // then
        assertThat(response).isEmpty();
    }

    // -------------------------------------------------------------------------
    // collectArtist
    // -------------------------------------------------------------------------

    @Test
    void should_trigger_artist_collect_when_mbid_given() {
        // given
        AdminArtistCollectRequest request = new AdminArtistCollectRequest("some-mbid-123");
        PipelineArtistCollectResult result = new PipelineArtistCollectResult(
                true, 1L, "some-mbid-123", "IU", null, List.of(), null);
        given(artistCollectLockRepository.tryLock("some-mbid-123")).willReturn("lock-token");
        given(dataPipelineClient.collectArtist("some-mbid-123")).willReturn(result);

        // when
        PipelineArtistCollectResult actual = adminService.collectArtist(request, false);

        // then
        verify(dataPipelineClient).collectArtist("some-mbid-123");
        verify(artistCollectLockRepository).unlock("some-mbid-123", "lock-token");
        assertThat(actual.success()).isTrue();
    }

    @Test
    void should_return_already_exists_without_calling_data_when_bot_requests_existing_mbid() {
        // given
        AdminArtistCollectRequest request = new AdminArtistCollectRequest("some-mbid-123");
        Artist artist = Artist.builder().id(7L).mbid("some-mbid-123").name("IU").build();
        given(artistCollectLockRepository.tryLock("some-mbid-123")).willReturn("lock-token");
        given(artistRepository.findByMbid("some-mbid-123")).willReturn(Optional.of(artist));

        // when
        PipelineArtistCollectResult actual = adminService.collectArtist(request, true);

        // then
        assertThat(actual).isEqualTo(new PipelineArtistCollectResult(
                false, 7L, "some-mbid-123", "IU", null, null, "already_exists"));
        verify(dataPipelineClient, never()).collectArtist(any());
        verify(artistCollectLockRepository).unlock("some-mbid-123", "lock-token");
    }

    @Test
    void should_call_data_when_bot_requests_new_mbid() {
        // given
        AdminArtistCollectRequest request = new AdminArtistCollectRequest("some-mbid-123");
        PipelineArtistCollectResult result = new PipelineArtistCollectResult(
                true, 1L, "some-mbid-123", "IU", null, List.of(), null);
        given(artistCollectLockRepository.tryLock("some-mbid-123")).willReturn("lock-token");
        given(artistRepository.findByMbid("some-mbid-123")).willReturn(Optional.empty());
        given(dataPipelineClient.collectArtist("some-mbid-123")).willReturn(result);

        // when
        PipelineArtistCollectResult actual = adminService.collectArtist(request, true);

        // then
        assertThat(actual).isEqualTo(result);
        verify(artistCollectLockRepository).unlock("some-mbid-123", "lock-token");
    }

    @Test
    void should_call_data_without_existence_check_when_admin_requests_existing_mbid() {
        // given
        AdminArtistCollectRequest request = new AdminArtistCollectRequest("some-mbid-123");
        PipelineArtistCollectResult result = new PipelineArtistCollectResult(
                true, 7L, "some-mbid-123", "IU", null, List.of(), null);
        given(artistCollectLockRepository.tryLock("some-mbid-123")).willReturn("lock-token");
        given(dataPipelineClient.collectArtist("some-mbid-123")).willReturn(result);

        // when
        PipelineArtistCollectResult actual = adminService.collectArtist(request, false);

        // then
        assertThat(actual).isEqualTo(result);
        verify(artistRepository, never()).findByMbid(any());
    }

    @Test
    void should_throw_pipeline_conflict_without_existence_check_when_bot_lock_already_held() {
        // given
        AdminArtistCollectRequest request = new AdminArtistCollectRequest("some-mbid-123");
        given(artistCollectLockRepository.tryLock("some-mbid-123")).willReturn(null);

        // when & then
        assertThatThrownBy(() -> adminService.collectArtist(request, true))
                .isInstanceOf(PipelineConflictException.class);
        verify(artistRepository, never()).findByMbid(any());
        verify(dataPipelineClient, never()).collectArtist(any());
    }

    @Test
    void should_throw_pipeline_conflict_exception_when_lock_already_held_by_another_request() {
        // given
        AdminArtistCollectRequest request = new AdminArtistCollectRequest("some-mbid-123");
        given(artistCollectLockRepository.tryLock("some-mbid-123")).willReturn(null);

        // when & then
        assertThatThrownBy(() -> adminService.collectArtist(request, false))
                .isInstanceOf(PipelineConflictException.class);
        verify(dataPipelineClient, never()).collectArtist(any());
        verify(artistCollectLockRepository, never()).unlock(any(), any());
    }

    @Test
    void should_release_lock_when_data_pipeline_client_throws() {
        // given
        AdminArtistCollectRequest request = new AdminArtistCollectRequest("some-mbid-123");
        given(artistCollectLockRepository.tryLock("some-mbid-123")).willReturn("lock-token");
        given(dataPipelineClient.collectArtist("some-mbid-123"))
                .willThrow(new PipelineConflictException());

        // when & then
        assertThatThrownBy(() -> adminService.collectArtist(request, false))
                .isInstanceOf(PipelineConflictException.class);
        verify(artistCollectLockRepository).unlock("some-mbid-123", "lock-token");
    }

    @Test
    void should_return_pipeline_result_when_unlock_fails_after_success() {
        // given
        AdminArtistCollectRequest request = new AdminArtistCollectRequest("some-mbid-123");
        PipelineArtistCollectResult result = new PipelineArtistCollectResult(
                true, 1L, "some-mbid-123", "IU", null, List.of(), null);
        given(artistCollectLockRepository.tryLock("some-mbid-123")).willReturn("lock-token");
        given(dataPipelineClient.collectArtist("some-mbid-123")).willReturn(result);
        willThrow(new RuntimeException("redis down"))
                .given(artistCollectLockRepository).unlock("some-mbid-123", "lock-token");

        // when
        PipelineArtistCollectResult actual = adminService.collectArtist(request, false);

        // then - unlock 실패가 성공 결과를 가리지 않는다
        assertThat(actual.success()).isTrue();
    }

    @Test
    void should_keep_original_exception_when_unlock_also_fails() {
        // given
        AdminArtistCollectRequest request = new AdminArtistCollectRequest("some-mbid-123");
        given(artistCollectLockRepository.tryLock("some-mbid-123")).willReturn("lock-token");
        given(dataPipelineClient.collectArtist("some-mbid-123"))
                .willThrow(new PipelineTimeoutException());
        willThrow(new RuntimeException("redis down"))
                .given(artistCollectLockRepository).unlock("some-mbid-123", "lock-token");

        // when & then - unlock 실패가 원래 예외(PipelineTimeoutException)를 가리지 않는다
        assertThatThrownBy(() -> adminService.collectArtist(request, false))
                .isInstanceOf(PipelineTimeoutException.class);
    }

    // -------------------------------------------------------------------------
    // collectConcert
    // -------------------------------------------------------------------------

    @Test
    void should_trigger_concert_collect_when_kopis_id_given() {
        // given
        AdminConcertCollectRequest request = new AdminConcertCollectRequest("PF123456");
        PipelineConcertCollectResult result = new PipelineConcertCollectResult(true, 10L, "YOASOBI Live", List.of(), null);
        given(dataPipelineClient.collectConcert("PF123456")).willReturn(result);

        // when
        PipelineConcertCollectResult actual = adminService.collectConcert(request);

        // then
        verify(dataPipelineClient).collectConcert("PF123456");
        assertThat(actual.success()).isTrue();
    }

    // -------------------------------------------------------------------------
    // forceChangeConcertState — is_coming 갱신 케이스 추가
    // -------------------------------------------------------------------------

    @Test
    void should_update_artist_is_coming_when_status_changed_to_upcoming() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.EXCLUDED);
        Artist artist = Artist.builder().id(ARTIST_ID).mbid("mbid-1").name("IU").isComing(false).build();
        ConcertArtist concertArtist = ConcertArtist.builder().concertId(CONCERT_ID).artistId(ARTIST_ID).build();
        AdminConcertStateUpdateRequest request = new AdminConcertStateUpdateRequest(ConcertStatus.UPCOMING, null);

        given(concertRepository.findById(CONCERT_ID)).willReturn(Optional.of(concert));
        given(concertArtistRepository.findByConcertId(CONCERT_ID)).willReturn(List.of(concertArtist));
        given(artistRepository.findAllById(List.of(ARTIST_ID))).willReturn(List.of(artist));
        given(concertRepository.existsActiveByArtistId(eq(ARTIST_ID), any())).willReturn(true);

        // when
        adminService.forceChangeConcertState(CONCERT_ID, request);

        // then
        assertThat(concert.getStatus()).isEqualTo(ConcertStatus.UPCOMING);
        assertThat(artist.isComing()).isTrue();
        verify(concertArtistRepository).findByConcertId(CONCERT_ID);
    }

    @Test
    void should_update_artist_is_coming_when_status_changed_to_ongoing() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.EXCLUDED);
        Artist artist = Artist.builder().id(ARTIST_ID).mbid("mbid-1").name("IU").isComing(false).build();
        ConcertArtist concertArtist = ConcertArtist.builder().concertId(CONCERT_ID).artistId(ARTIST_ID).build();
        AdminConcertStateUpdateRequest request = new AdminConcertStateUpdateRequest(ConcertStatus.ONGOING, null);

        given(concertRepository.findById(CONCERT_ID)).willReturn(Optional.of(concert));
        given(concertArtistRepository.findByConcertId(CONCERT_ID)).willReturn(List.of(concertArtist));
        given(artistRepository.findAllById(List.of(ARTIST_ID))).willReturn(List.of(artist));
        given(concertRepository.existsActiveByArtistId(eq(ARTIST_ID), any())).willReturn(true);

        // when
        adminService.forceChangeConcertState(CONCERT_ID, request);

        // then
        assertThat(concert.getStatus()).isEqualTo(ConcertStatus.ONGOING);
        assertThat(artist.isComing()).isTrue();
        verify(concertArtistRepository).findByConcertId(CONCERT_ID);
    }

    // -------------------------------------------------------------------------
    // getExcludedConcerts
    // -------------------------------------------------------------------------

    @Test
    void should_return_excluded_concerts_with_artist_info_when_concert_artist_exists() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.EXCLUDED);
        Artist artist = Artist.builder().id(ARTIST_ID).mbid("mbid-1").name("IU").isComing(false).build();
        ConcertArtist concertArtist = ConcertArtist.builder().concertId(CONCERT_ID).artistId(ARTIST_ID).build();
        Page<Concert> page = new PageImpl<>(List.of(concert), PAGEABLE, 1);

        given(concertRepository.findByStatus(ConcertStatus.EXCLUDED, PAGEABLE)).willReturn(page);
        given(concertArtistRepository.findByConcertIdIn(List.of(CONCERT_ID))).willReturn(List.of(concertArtist));
        given(artistRepository.findAllById(List.of(ARTIST_ID))).willReturn(List.of(artist));

        // when
        PageResponse<AdminExcludedConcertResponse> response = adminService.getExcludedConcerts(PAGEABLE);

        // then
        assertThat(response.content()).hasSize(1);
        assertThat(response.content().get(0).id()).isEqualTo(CONCERT_ID);
        assertThat(response.content().get(0).artists()).hasSize(1);
        assertThat(response.content().get(0).artists().get(0).artistId()).isEqualTo(ARTIST_ID);
        assertThat(response.content().get(0).artists().get(0).name()).isEqualTo("IU");
    }

    @Test
    void should_return_empty_artist_list_when_excluded_concert_has_no_concert_artist() {
        // given
        Concert concert = buildConcert(CONCERT_ID, ConcertStatus.EXCLUDED);
        Page<Concert> page = new PageImpl<>(List.of(concert), PAGEABLE, 1);

        given(concertRepository.findByStatus(ConcertStatus.EXCLUDED, PAGEABLE)).willReturn(page);
        given(concertArtistRepository.findByConcertIdIn(List.of(CONCERT_ID))).willReturn(List.of());
        given(artistRepository.findAllById(List.of())).willReturn(List.of());

        // when
        PageResponse<AdminExcludedConcertResponse> response = adminService.getExcludedConcerts(PAGEABLE);

        // then
        assertThat(response.content()).hasSize(1);
        assertThat(response.content().get(0).id()).isEqualTo(CONCERT_ID);
        assertThat(response.content().get(0).artists()).isEmpty();
    }

    @Test
    void should_return_empty_page_when_no_excluded_concerts_exist() {
        // given
        Page<Concert> emptyPage = new PageImpl<>(List.of(), PAGEABLE, 0);
        given(concertRepository.findByStatus(ConcertStatus.EXCLUDED, PAGEABLE)).willReturn(emptyPage);

        // when
        PageResponse<AdminExcludedConcertResponse> response = adminService.getExcludedConcerts(PAGEABLE);

        // then
        assertThat(response.content()).isEmpty();
        assertThat(response.totalElements()).isZero();
    }

    // -------------------------------------------------------------------------
    // searchLocalArtists
    // -------------------------------------------------------------------------

    @Test
    void should_escape_like_wildcards_when_searching_local_artists_with_wildcards() {
        // given
        given(artistRepository.findByNameOrAliasContainingIgnoreCase("50\\%\\_a", PAGEABLE)).willReturn(Page.empty());

        // when
        adminService.searchLocalArtists("50%_a", PAGEABLE);

        // then
        verify(artistRepository).findByNameOrAliasContainingIgnoreCase("50\\%\\_a", PAGEABLE);
    }

    @Test
    void should_return_artist_id_and_name_when_matching_artists_found() {
        // given
        Artist artist = Artist.builder().id(ARTIST_ID).mbid("mbid-1").name("IU").isComing(true).build();
        Page<Artist> page = new PageImpl<>(List.of(artist), PAGEABLE, 1);
        given(artistRepository.findByNameOrAliasContainingIgnoreCase("IU", PAGEABLE)).willReturn(page);

        // when
        PageResponse<AdminArtistSearchResult> response = adminService.searchLocalArtists("IU", PAGEABLE);

        // then
        assertThat(response.content()).hasSize(1);
        assertThat(response.content().get(0).id()).isEqualTo(ARTIST_ID);
        assertThat(response.content().get(0).name()).isEqualTo("IU");
        assertThat(response.totalElements()).isEqualTo(1);
    }

    @Test
    void should_return_empty_page_when_no_local_artists_match() {
        // given
        Page<Artist> emptyPage = new PageImpl<>(List.of(), PAGEABLE, 0);
        given(artistRepository.findByNameOrAliasContainingIgnoreCase("존재하지않는아티스트", PAGEABLE)).willReturn(emptyPage);

        // when
        PageResponse<AdminArtistSearchResult> response = adminService.searchLocalArtists("존재하지않는아티스트", PAGEABLE);

        // then
        assertThat(response.content()).isEmpty();
        assertThat(response.totalElements()).isZero();
    }

    // -------------------------------------------------------------------------
    // getNotices
    // -------------------------------------------------------------------------

    @Test
    void should_return_paginated_notices_when_notices_exist() {
        // given
        Notice notice = buildNotice(NOTICE_ID, "점검 안내", noticeContentJson("9월 20일 점검이 진행됩니다."), true);
        Page<Notice> page = new PageImpl<>(List.of(notice), PAGEABLE, 1);
        given(noticeRepository.findAll(PAGEABLE)).willReturn(page);

        // when
        PageResponse<AdminNoticeListItemResponse> response = adminService.getNotices(PAGEABLE);

        // then
        assertThat(response.content()).hasSize(1);
        assertThat(response.content().get(0).id()).isEqualTo(NOTICE_ID);
        assertThat(response.content().get(0).title()).isEqualTo("점검 안내");
        assertThat(response.content().get(0).active()).isTrue();
    }

    // -------------------------------------------------------------------------
    // getAdminNotice
    // -------------------------------------------------------------------------

    @Test
    void should_return_notice_detail_when_valid_id_given() {
        // given
        Notice notice = buildNotice(NOTICE_ID, "점검 안내", noticeContentJson("9월 20일 점검이 진행됩니다."), true);
        given(noticeRepository.findById(NOTICE_ID)).willReturn(Optional.of(notice));

        // when
        AdminNoticeDetailResponse response = adminService.getAdminNotice(NOTICE_ID);

        // then
        assertThat(response.id()).isEqualTo(NOTICE_ID);
        assertThat(response.title()).isEqualTo("점검 안내");
        assertThat(response.content()).isEqualTo(noticeContent("9월 20일 점검이 진행됩니다."));
        assertThat(response.active()).isTrue();
    }

    @Test
    void should_return_inactive_notice_when_notice_is_deactivated() {
        // given
        Notice notice = buildNotice(NOTICE_ID, "종료된 공지", noticeContentJson("이벤트가 종료되었습니다."), false);
        given(noticeRepository.findById(NOTICE_ID)).willReturn(Optional.of(notice));

        // when
        AdminNoticeDetailResponse response = adminService.getAdminNotice(NOTICE_ID);

        // then
        assertThat(response.active()).isFalse();
    }

    @Test
    void should_throw_notice_not_found_when_get_admin_notice_with_invalid_id() {
        // given
        given(noticeRepository.findById(999L)).willReturn(Optional.empty());

        // when & then
        assertThatThrownBy(() -> adminService.getAdminNotice(999L))
                .isInstanceOf(NoticeNotFoundException.class);
    }

    // -------------------------------------------------------------------------
    // createNotice
    // -------------------------------------------------------------------------

    @Test
    void should_create_active_notice_when_active_is_null() {
        // given
        AdminNoticeCreateRequest request = new AdminNoticeCreateRequest("점검 안내", noticeContent("9월 20일 점검이 진행됩니다."), null);
        given(noticeRepository.save(any(Notice.class))).willAnswer(invocation -> invocation.getArgument(0));

        // when
        adminService.createNotice(ADMIN_ID, request);

        // then
        ArgumentCaptor<Notice> captor = ArgumentCaptor.forClass(Notice.class);
        verify(noticeRepository).save(captor.capture());
        assertThat(captor.getValue().isActive()).isTrue();
        assertThat(captor.getValue().getUserId()).isEqualTo(ADMIN_ID);
    }

    @Test
    void should_attach_notice_images_to_saved_notice_when_content_has_image() {
        // given
        AdminNoticeCreateRequest request = new AdminNoticeCreateRequest("사진 공지", noticeContentWithImage(), null);
        AttachmentPlan plan = new AttachmentPlan(ImageUploadTargetType.NOTICE, List.of(1L), List.of(),
                ContentImageInvalidException::new);
        given(imageUploadAttachmentService.plan(eq(ImageUploadTargetType.NOTICE), isNull(),
                eq(List.of(NOTICE_IMAGE_URL)), eq(UploadPurpose.NOTICE), eq(ADMIN_ID), any())).willReturn(plan);
        given(noticeRepository.save(any(Notice.class))).willAnswer(invocation -> {
            Notice saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", NOTICE_ID);
            return saved;
        });

        // when
        adminService.createNotice(ADMIN_ID, request);

        // then
        verify(imageUploadAttachmentService).apply(plan, NOTICE_ID);
    }

    @Test
    void should_throw_content_image_invalid_and_not_save_when_notice_image_unusable() {
        // given
        AdminNoticeCreateRequest request = new AdminNoticeCreateRequest("사진 공지", noticeContentWithImage(), null);
        given(imageUploadAttachmentService.plan(any(), any(), any(), any(), any(), any()))
                .willThrow(new ContentImageInvalidException());

        // when & then
        assertThatThrownBy(() -> adminService.createNotice(ADMIN_ID, request))
                .isInstanceOf(ContentImageInvalidException.class);
        verify(noticeRepository, never()).save(any());
    }

    @Test
    void should_create_inactive_notice_when_active_is_false() {
        // given
        AdminNoticeCreateRequest request = new AdminNoticeCreateRequest("임시 저장 공지", noticeContent("아직 게시하지 않습니다."), false);
        given(noticeRepository.save(any(Notice.class))).willAnswer(invocation -> invocation.getArgument(0));

        // when
        adminService.createNotice(ADMIN_ID, request);

        // then
        ArgumentCaptor<Notice> captor = ArgumentCaptor.forClass(Notice.class);
        verify(noticeRepository).save(captor.capture());
        assertThat(captor.getValue().isActive()).isFalse();
    }

    @Test
    void should_save_content_without_disallowed_attrs_when_create_notice_content_has_paragraph_text_align() {
        // given
        Map<String, Object> content = Map.of("type", "doc", "content", List.of(
                Map.of("type", "paragraph", "attrs", Map.of("textAlign", "center"), "content", List.of(
                        Map.of("type", "text", "text", "9월 20일 점검이 진행됩니다.")
                ))
        ));
        AdminNoticeCreateRequest request = new AdminNoticeCreateRequest("점검 안내", content, null);
        given(noticeRepository.save(any(Notice.class))).willAnswer(invocation -> invocation.getArgument(0));

        // when
        adminService.createNotice(ADMIN_ID, request);

        // then
        ArgumentCaptor<Notice> captor = ArgumentCaptor.forClass(Notice.class);
        verify(noticeRepository).save(captor.capture());
        assertThat(captor.getValue().getContent()).isEqualTo(noticeContentJson("9월 20일 점검이 진행됩니다."));
    }

    @Test
    void should_throw_content_invalid_format_exception_and_not_save_when_create_notice_content_has_disallowed_node() {
        // given
        AdminNoticeCreateRequest request = new AdminNoticeCreateRequest("점검 안내", contentWithDisallowedNode(), null);

        // when & then
        assertThatThrownBy(() -> adminService.createNotice(ADMIN_ID, request))
                .isInstanceOf(ContentInvalidFormatException.class)
                .hasMessage(ErrorCode.CONTENT_INVALID_FORMAT.getMessage());
        verify(noticeRepository, never()).save(any(Notice.class));
    }

    @Test
    void should_throw_content_too_long_exception_and_not_save_when_create_notice_content_text_exceeds_10000() {
        // given
        AdminNoticeCreateRequest request = new AdminNoticeCreateRequest("점검 안내", noticeContent("a".repeat(10001)), null);

        // when & then
        assertThatThrownBy(() -> adminService.createNotice(ADMIN_ID, request))
                .isInstanceOf(ContentTooLongException.class)
                .hasMessage(ErrorCode.CONTENT_TOO_LONG.getMessage());
        verify(noticeRepository, never()).save(any(Notice.class));
    }

    // -------------------------------------------------------------------------
    // updateNotice
    // -------------------------------------------------------------------------

    @Test
    void should_update_title_and_content_when_update_request_given() {
        // given
        Notice notice = buildNotice(NOTICE_ID, "점검 안내", noticeContentJson("9월 20일 점검이 진행됩니다."), true);
        AdminNoticeUpdateRequest request =
                new AdminNoticeUpdateRequest("점검 안내 (수정)", noticeContent("9월 21일로 연기되었습니다."), null);
        given(noticeRepository.findByIdForUpdate(NOTICE_ID)).willReturn(Optional.of(notice));

        // when
        adminService.updateNotice(ADMIN_ID, NOTICE_ID, request);

        // then
        assertThat(notice.getTitle()).isEqualTo("점검 안내 (수정)");
        assertThat(notice.getContent()).isEqualTo(noticeContentJson("9월 21일로 연기되었습니다."));
    }

    @Test
    void should_sync_notice_images_by_saving_admin_when_content_given_on_update() {
        // given
        Notice notice = buildNotice(NOTICE_ID, "점검 안내", noticeContentJson("본문"), true);
        given(noticeRepository.findByIdForUpdate(NOTICE_ID)).willReturn(Optional.of(notice));
        AttachmentPlan plan = new AttachmentPlan(ImageUploadTargetType.NOTICE, List.of(), List.of(3L),
                ContentImageInvalidException::new);
        given(imageUploadAttachmentService.plan(eq(ImageUploadTargetType.NOTICE), eq(NOTICE_ID),
                eq(List.of(NOTICE_IMAGE_URL)), eq(UploadPurpose.NOTICE), eq(ADMIN_ID), any())).willReturn(plan);
        AdminNoticeUpdateRequest request = new AdminNoticeUpdateRequest(null, noticeContentWithImage(), null);

        // when
        adminService.updateNotice(ADMIN_ID, NOTICE_ID, request);

        // then
        verify(imageUploadAttachmentService).apply(plan, NOTICE_ID);
    }

    @Test
    void should_keep_content_when_update_request_content_is_null() {
        // given
        Notice notice = buildNotice(NOTICE_ID, "점검 안내", noticeContentJson("9월 20일 점검이 진행됩니다."), true);
        AdminNoticeUpdateRequest request = new AdminNoticeUpdateRequest("점검 안내 (수정)", null, null);
        given(noticeRepository.findByIdForUpdate(NOTICE_ID)).willReturn(Optional.of(notice));

        // when
        adminService.updateNotice(ADMIN_ID, NOTICE_ID, request);

        // then
        assertThat(notice.getContent()).isEqualTo(noticeContentJson("9월 20일 점검이 진행됩니다."));
    }

    @Test
    void should_throw_content_invalid_format_exception_and_keep_content_when_update_notice_content_has_disallowed_node() {
        // given
        Notice notice = buildNotice(NOTICE_ID, "점검 안내", noticeContentJson("9월 20일 점검이 진행됩니다."), true);
        AdminNoticeUpdateRequest request = new AdminNoticeUpdateRequest(null, contentWithDisallowedNode(), null);
        given(noticeRepository.findByIdForUpdate(NOTICE_ID)).willReturn(Optional.of(notice));

        // when & then
        assertThatThrownBy(() -> adminService.updateNotice(ADMIN_ID, NOTICE_ID, request))
                .isInstanceOf(ContentInvalidFormatException.class)
                .hasMessage(ErrorCode.CONTENT_INVALID_FORMAT.getMessage());
        assertThat(notice.getContent()).isEqualTo(noticeContentJson("9월 20일 점검이 진행됩니다."));
    }

    @Test
    void should_activate_notice_when_active_true_given() {
        // given
        Notice notice = buildNotice(NOTICE_ID, "점검 안내", noticeContentJson("9월 20일 점검이 진행됩니다."), false);
        AdminNoticeUpdateRequest request = new AdminNoticeUpdateRequest(null, null, true);
        given(noticeRepository.findByIdForUpdate(NOTICE_ID)).willReturn(Optional.of(notice));

        // when
        adminService.updateNotice(ADMIN_ID, NOTICE_ID, request);

        // then
        assertThat(notice.isActive()).isTrue();
    }

    @Test
    void should_deactivate_notice_when_active_false_given() {
        // given
        Notice notice = buildNotice(NOTICE_ID, "점검 안내", noticeContentJson("9월 20일 점검이 진행됩니다."), true);
        AdminNoticeUpdateRequest request = new AdminNoticeUpdateRequest(null, null, false);
        given(noticeRepository.findByIdForUpdate(NOTICE_ID)).willReturn(Optional.of(notice));

        // when
        adminService.updateNotice(ADMIN_ID, NOTICE_ID, request);

        // then
        assertThat(notice.isActive()).isFalse();
    }

    @Test
    void should_not_change_active_status_when_active_is_null() {
        // given
        Notice notice = buildNotice(NOTICE_ID, "점검 안내", noticeContentJson("9월 20일 점검이 진행됩니다."), true);
        AdminNoticeUpdateRequest request = new AdminNoticeUpdateRequest("점검 안내 (수정)", null, null);
        given(noticeRepository.findByIdForUpdate(NOTICE_ID)).willReturn(Optional.of(notice));

        // when
        adminService.updateNotice(ADMIN_ID, NOTICE_ID, request);

        // then
        assertThat(notice.isActive()).isTrue();
    }

    @Test
    void should_throw_notice_not_found_when_update_target_does_not_exist() {
        // given
        AdminNoticeUpdateRequest request = new AdminNoticeUpdateRequest("제목", null, null);
        given(noticeRepository.findByIdForUpdate(999L)).willReturn(Optional.empty());

        // when & then
        assertThatThrownBy(() -> adminService.updateNotice(ADMIN_ID, 999L, request))
                .isInstanceOf(NoticeNotFoundException.class);
    }

    // -------------------------------------------------------------------------
    // deleteNotice
    // -------------------------------------------------------------------------

    @Test
    void should_delete_notice_when_valid_id_given() {
        // given
        Notice notice = buildNotice(NOTICE_ID, "점검 안내", noticeContentJson("9월 20일 점검이 진행됩니다."), true);
        given(noticeRepository.findByIdForUpdate(NOTICE_ID)).willReturn(Optional.of(notice));

        // when
        adminService.deleteNotice(NOTICE_ID);

        // then
        verify(imageUploadAttachmentService).releaseAll(ImageUploadTargetType.NOTICE, NOTICE_ID);
        verify(noticeRepository).delete(notice);
    }

    @Test
    void should_throw_notice_not_found_when_delete_target_does_not_exist() {
        // given
        given(noticeRepository.findByIdForUpdate(999L)).willReturn(Optional.empty());

        // when & then
        assertThatThrownBy(() -> adminService.deleteNotice(999L))
                .isInstanceOf(NoticeNotFoundException.class);
        verify(noticeRepository, never()).delete(any());
    }
    // -------------------------------------------------------------------------
    // getReports
    // -------------------------------------------------------------------------

    @Test
    void should_return_empty_reporter_nickname_when_reporter_has_withdrawn() {
        // given
        Report report = buildReport(ReportTargetType.POST, TARGET_ID, ReportStatus.PENDING);
        Page<Report> page = new PageImpl<>(List.of(report), PAGEABLE, 1);
        given(reportRepository.findAll(PAGEABLE)).willReturn(page);
        given(userRepository.findAllByIdIn(List.of(REPORTER_ID))).willReturn(List.of(buildUser(REPORTER_ID, null)));

        // when
        PageResponse<AdminReportListItemResponse> response = adminService.getReports(null, null, PAGEABLE);

        // then
        assertThat(response.content().get(0).reporterNickname()).isEmpty();
    }

    @Test
    void should_call_find_all_when_target_type_and_status_are_null() {
        // given
        Report report = buildReport(ReportTargetType.POST, TARGET_ID, ReportStatus.PENDING);
        Page<Report> page = new PageImpl<>(List.of(report), PAGEABLE, 1);
        given(reportRepository.findAll(PAGEABLE)).willReturn(page);
        given(userRepository.findAllByIdIn(List.of(REPORTER_ID))).willReturn(List.of(buildUser(REPORTER_ID, "신고자닉네임")));

        // when
        PageResponse<AdminReportListItemResponse> response = adminService.getReports(null, null, PAGEABLE);

        // then
        verify(reportRepository).findAll(PAGEABLE);
        assertThat(response.content()).hasSize(1);
        assertThat(response.content().get(0).reporterNickname()).isEqualTo("신고자닉네임");
    }

    @Test
    void should_call_find_all_by_target_type_when_only_target_type_given() {
        // given
        Report report = buildReport(ReportTargetType.POST, TARGET_ID, ReportStatus.PENDING);
        Page<Report> page = new PageImpl<>(List.of(report), PAGEABLE, 1);
        given(reportRepository.findAllByTargetType(ReportTargetType.POST, PAGEABLE)).willReturn(page);
        given(userRepository.findAllByIdIn(List.of(REPORTER_ID))).willReturn(List.of(buildUser(REPORTER_ID, "신고자닉네임")));

        // when
        PageResponse<AdminReportListItemResponse> response = adminService.getReports(ReportTargetType.POST, null, PAGEABLE);

        // then
        verify(reportRepository).findAllByTargetType(ReportTargetType.POST, PAGEABLE);
        assertThat(response.content()).hasSize(1);
    }

    @Test
    void should_call_find_all_by_status_when_only_status_given_for_reports() {
        // given
        Report report = buildReport(ReportTargetType.POST, TARGET_ID, ReportStatus.PENDING);
        Page<Report> page = new PageImpl<>(List.of(report), PAGEABLE, 1);
        given(reportRepository.findAllByStatus(ReportStatus.PENDING, PAGEABLE)).willReturn(page);
        given(userRepository.findAllByIdIn(List.of(REPORTER_ID))).willReturn(List.of(buildUser(REPORTER_ID, "신고자닉네임")));

        // when
        PageResponse<AdminReportListItemResponse> response = adminService.getReports(null, ReportStatus.PENDING, PAGEABLE);

        // then
        verify(reportRepository).findAllByStatus(ReportStatus.PENDING, PAGEABLE);
        assertThat(response.content()).hasSize(1);
    }

    @Test
    void should_call_find_all_by_target_type_and_status_when_both_given() {
        // given
        Report report = buildReport(ReportTargetType.POST, TARGET_ID, ReportStatus.PENDING);
        Page<Report> page = new PageImpl<>(List.of(report), PAGEABLE, 1);
        given(reportRepository.findAllByTargetTypeAndStatus(ReportTargetType.POST, ReportStatus.PENDING, PAGEABLE))
                .willReturn(page);
        given(userRepository.findAllByIdIn(List.of(REPORTER_ID))).willReturn(List.of(buildUser(REPORTER_ID, "신고자닉네임")));

        // when
        PageResponse<AdminReportListItemResponse> response =
                adminService.getReports(ReportTargetType.POST, ReportStatus.PENDING, PAGEABLE);

        // then
        verify(reportRepository).findAllByTargetTypeAndStatus(ReportTargetType.POST, ReportStatus.PENDING, PAGEABLE);
        assertThat(response.content()).hasSize(1);
    }

    // -------------------------------------------------------------------------
    // getReportDetail
    // -------------------------------------------------------------------------

    @Test
    void should_return_report_detail_when_valid_id_given() {
        // given
        Report report = buildReport(ReportTargetType.POST, TARGET_ID, ReportStatus.PENDING);
        given(reportRepository.findById(REPORT_ID)).willReturn(Optional.of(report));
        given(userRepository.findById(REPORTER_ID)).willReturn(Optional.of(buildUser(REPORTER_ID, "신고자닉네임")));

        // when
        AdminReportDetailResponse response = adminService.getReportDetail(REPORT_ID);

        // then
        assertThat(response.id()).isEqualTo(REPORT_ID);
        assertThat(response.targetType()).isEqualTo(ReportTargetType.POST);
        assertThat(response.targetId()).isEqualTo(TARGET_ID);
        assertThat(response.reason()).isEqualTo(ReportReason.SPAM);
        assertThat(response.detail()).isEqualTo("광고성 게시글입니다.");
        assertThat(response.status()).isEqualTo(ReportStatus.PENDING);
        assertThat(response.reporterId()).isEqualTo(REPORTER_ID);
        assertThat(response.reporterNickname()).isEqualTo("신고자닉네임");
    }

    @Test
    void should_return_target_author_with_suspension_when_post_author_is_suspended() {
        // given
        Report report = buildReport(ReportTargetType.POST, TARGET_ID, ReportStatus.PENDING);
        User author = buildUser(TARGET_AUTHOR_ID, "작성자");
        LocalDateTime until = LocalDateTime.of(2026, 11, 5, 12, 0, 0);
        author.suspend(until, ReportReason.SPAM, null);
        given(reportRepository.findById(REPORT_ID)).willReturn(Optional.of(report));
        given(userRepository.findById(REPORTER_ID)).willReturn(Optional.of(buildUser(REPORTER_ID, "신고자닉네임")));
        given(postRepository.findById(TARGET_ID)).willReturn(Optional.of(Post.builder().id(TARGET_ID).userId(TARGET_AUTHOR_ID).build()));
        given(userRepository.findById(TARGET_AUTHOR_ID)).willReturn(Optional.of(author));

        // when
        AdminReportDetailResponse response = adminService.getReportDetail(REPORT_ID);

        // then
        assertThat(response.targetAuthorId()).isEqualTo(TARGET_AUTHOR_ID);
        assertThat(response.targetAuthorNickname()).isEqualTo("작성자");
        assertThat(response.targetAuthorSuspended()).isTrue();
        assertThat(response.targetAuthorSuspendedUntil()).isEqualTo(until);
    }

    @Test
    void should_return_comment_author_without_suspension_when_comment_author_is_active() {
        // given
        Report report = buildReport(ReportTargetType.COMMENT, TARGET_ID, ReportStatus.PENDING);
        given(reportRepository.findById(REPORT_ID)).willReturn(Optional.of(report));
        given(userRepository.findById(REPORTER_ID)).willReturn(Optional.of(buildUser(REPORTER_ID, "신고자닉네임")));
        given(commentRepository.findById(TARGET_ID)).willReturn(Optional.of(Comment.builder().id(TARGET_ID).userId(TARGET_AUTHOR_ID).build()));
        given(userRepository.findById(TARGET_AUTHOR_ID)).willReturn(Optional.of(buildUser(TARGET_AUTHOR_ID, "작성자")));

        // when
        AdminReportDetailResponse response = adminService.getReportDetail(REPORT_ID);

        // then
        assertThat(response.targetAuthorId()).isEqualTo(TARGET_AUTHOR_ID);
        assertThat(response.targetAuthorSuspended()).isFalse();
        assertThat(response.targetAuthorSuspendedUntil()).isNull();
    }

    @Test
    void should_return_null_target_author_when_reported_post_was_deleted() {
        // given
        Report report = buildReport(ReportTargetType.POST, TARGET_ID, ReportStatus.RESOLVED);
        given(reportRepository.findById(REPORT_ID)).willReturn(Optional.of(report));
        given(userRepository.findById(REPORTER_ID)).willReturn(Optional.of(buildUser(REPORTER_ID, "신고자닉네임")));
        given(postRepository.findById(TARGET_ID)).willReturn(Optional.empty());

        // when
        AdminReportDetailResponse response = adminService.getReportDetail(REPORT_ID);

        // then
        assertThat(response.targetAuthorId()).isNull();
        assertThat(response.targetAuthorNickname()).isNull();
        assertThat(response.targetAuthorSuspended()).isFalse();
    }

    @Test
    void should_throw_report_not_found_when_report_id_does_not_exist() {
        // given
        given(reportRepository.findById(999L)).willReturn(Optional.empty());

        // when & then
        assertThatThrownBy(() -> adminService.getReportDetail(999L))
                .isInstanceOf(ReportNotFoundException.class);
    }

    // -------------------------------------------------------------------------
    // updateReportStatus
    // -------------------------------------------------------------------------

    @Test
    void should_update_status_without_deleting_target_when_delete_target_is_null() {
        // given
        Report report = buildReport(ReportTargetType.POST, TARGET_ID, ReportStatus.PENDING);
        AdminReportStatusUpdateRequest request = new AdminReportStatusUpdateRequest(ReportStatus.RESOLVED, "처리 완료", null, null);
        given(reportRepository.findById(REPORT_ID)).willReturn(Optional.of(report));

        // when
        adminService.updateReportStatus(REPORT_ID, request);

        // then
        assertThat(report.getStatus()).isEqualTo(ReportStatus.RESOLVED);
        assertThat(report.getAdminNote()).isEqualTo("처리 완료");
        verify(postService, never()).adminDelete(any());
        verify(commentService, never()).adminDelete(any());
    }

    @Test
    void should_not_delete_target_when_delete_target_is_false() {
        // given
        Report report = buildReport(ReportTargetType.POST, TARGET_ID, ReportStatus.PENDING);
        AdminReportStatusUpdateRequest request = new AdminReportStatusUpdateRequest(ReportStatus.REJECTED, "정상 게시글입니다.", false, null);
        given(reportRepository.findById(REPORT_ID)).willReturn(Optional.of(report));

        // when
        adminService.updateReportStatus(REPORT_ID, request);

        // then
        assertThat(report.getStatus()).isEqualTo(ReportStatus.REJECTED);
        verify(postService, never()).adminDelete(any());
        verify(commentService, never()).adminDelete(any());
    }

    @Test
    void should_delete_post_when_delete_target_true_and_target_type_post() {
        // given
        Report report = buildReport(ReportTargetType.POST, TARGET_ID, ReportStatus.PENDING);
        AdminReportStatusUpdateRequest request = new AdminReportStatusUpdateRequest(ReportStatus.RESOLVED, "삭제 처리", true, null);
        given(reportRepository.findById(REPORT_ID)).willReturn(Optional.of(report));

        // when
        adminService.updateReportStatus(REPORT_ID, request);

        // then
        verify(postService).adminDelete(TARGET_ID);
        verify(commentService, never()).adminDelete(any());
    }

    @Test
    void should_delete_comment_when_delete_target_true_and_target_type_comment() {
        // given
        Report report = buildReport(ReportTargetType.COMMENT, TARGET_ID, ReportStatus.PENDING);
        AdminReportStatusUpdateRequest request = new AdminReportStatusUpdateRequest(ReportStatus.RESOLVED, "삭제 처리", true, null);
        given(reportRepository.findById(REPORT_ID)).willReturn(Optional.of(report));

        // when
        adminService.updateReportStatus(REPORT_ID, request);

        // then
        verify(commentService).adminDelete(TARGET_ID);
        verify(postService, never()).adminDelete(any());
    }

    @Test
    void should_suspend_post_author_before_deleting_post_when_suspend_and_delete_target_given() {
        // given
        Report report = buildReport(ReportTargetType.POST, TARGET_ID, ReportStatus.PENDING);
        AdminUserSuspendRequest suspend = new AdminUserSuspendRequest(7, ReportReason.SPAM, "광고 도배");
        AdminReportStatusUpdateRequest request = new AdminReportStatusUpdateRequest(ReportStatus.RESOLVED, "정지 처리", true, suspend);
        given(reportRepository.findById(REPORT_ID)).willReturn(Optional.of(report));
        given(postRepository.findById(TARGET_ID)).willReturn(Optional.of(Post.builder().id(TARGET_ID).userId(TARGET_AUTHOR_ID).build()));

        // when
        adminService.updateReportStatus(REPORT_ID, request);

        // then
        InOrder inOrder = inOrder(suspensionService, postService);
        inOrder.verify(suspensionService).suspend(TARGET_AUTHOR_ID,
                new SuspensionCommand(SuspensionDuration.DAYS_7, ReportReason.SPAM, "광고 도배"));
        inOrder.verify(postService).adminDelete(TARGET_ID);
        assertThat(report.getStatus()).isEqualTo(ReportStatus.RESOLVED);
    }

    @Test
    void should_suspend_comment_author_permanently_when_suspend_days_is_null() {
        // given
        Report report = buildReport(ReportTargetType.COMMENT, TARGET_ID, ReportStatus.PENDING);
        AdminUserSuspendRequest suspend = new AdminUserSuspendRequest(null, ReportReason.ILLEGAL, null);
        AdminReportStatusUpdateRequest request = new AdminReportStatusUpdateRequest(ReportStatus.RESOLVED, null, null, suspend);
        given(reportRepository.findById(REPORT_ID)).willReturn(Optional.of(report));
        given(commentRepository.findById(TARGET_ID)).willReturn(Optional.of(Comment.builder().id(TARGET_ID).userId(TARGET_AUTHOR_ID).build()));

        // when
        adminService.updateReportStatus(REPORT_ID, request);

        // then
        verify(suspensionService).suspend(TARGET_AUTHOR_ID,
                new SuspensionCommand(SuspensionDuration.PERMANENT, ReportReason.ILLEGAL, null));
        verify(commentService, never()).adminDelete(any());
    }

    @Test
    void should_throw_report_target_not_found_when_suspend_given_but_target_is_gone() {
        // given
        Report report = buildReport(ReportTargetType.POST, TARGET_ID, ReportStatus.PENDING);
        AdminUserSuspendRequest suspend = new AdminUserSuspendRequest(30, ReportReason.SPAM, null);
        AdminReportStatusUpdateRequest request = new AdminReportStatusUpdateRequest(ReportStatus.RESOLVED, null, true, suspend);
        given(reportRepository.findById(REPORT_ID)).willReturn(Optional.of(report));
        given(postRepository.findById(TARGET_ID)).willReturn(Optional.empty());

        // when & then
        assertThatThrownBy(() -> adminService.updateReportStatus(REPORT_ID, request))
                .isInstanceOf(ReportTargetNotFoundException.class);
        verify(suspensionService, never()).suspend(any(), any());
        verify(postService, never()).adminDelete(any());
    }

    @Test
    void should_throw_invalid_input_and_not_suspend_when_suspend_days_is_unsupported() {
        // given
        Report report = buildReport(ReportTargetType.POST, TARGET_ID, ReportStatus.PENDING);
        AdminUserSuspendRequest suspend = new AdminUserSuspendRequest(3, ReportReason.SPAM, null);
        AdminReportStatusUpdateRequest request = new AdminReportStatusUpdateRequest(ReportStatus.RESOLVED, null, null, suspend);
        given(reportRepository.findById(REPORT_ID)).willReturn(Optional.of(report));
        given(postRepository.findById(TARGET_ID)).willReturn(Optional.of(Post.builder().id(TARGET_ID).userId(TARGET_AUTHOR_ID).build()));

        // when & then
        assertThatThrownBy(() -> adminService.updateReportStatus(REPORT_ID, request))
                .isInstanceOf(InvalidInputException.class);
        verify(suspensionService, never()).suspend(any(), any());
    }

    @Test
    void should_throw_report_not_found_when_update_target_does_not_exist() {
        // given
        AdminReportStatusUpdateRequest request = new AdminReportStatusUpdateRequest(ReportStatus.RESOLVED, null, null, null);
        given(reportRepository.findById(999L)).willReturn(Optional.empty());

        // when & then
        assertThatThrownBy(() -> adminService.updateReportStatus(999L, request))
                .isInstanceOf(ReportNotFoundException.class);
    }

    // -------------------------------------------------------------------------
    // searchUsers
    // -------------------------------------------------------------------------

    @Test
    void should_search_not_withdrawn_users_by_keyword_when_keyword_given() {
        // given
        User user = buildUser(USER_ID, "아이유팬");
        ReflectionTestUtils.setField(user, "createdAt", CREATED_AT);
        given(userRepository.searchByEmailOrNickname("아이유", List.of(UserStatus.ACTIVE, UserStatus.SUSPENDED), PAGEABLE))
                .willReturn(new PageImpl<>(List.of(user), PAGEABLE, 1));

        // when
        PageResponse<AdminUserListItemResponse> response = adminService.searchUsers(" 아이유 ", PAGEABLE);

        // then
        assertThat(response.content()).hasSize(1);
        assertThat(response.content().get(0).id()).isEqualTo(USER_ID);
        assertThat(response.content().get(0).nickname()).isEqualTo("아이유팬");
        assertThat(response.content().get(0).status()).isEqualTo(UserStatus.ACTIVE);
    }

    @Test
    void should_list_all_not_withdrawn_users_when_keyword_is_blank() {
        // given
        given(userRepository.findByStatusIn(List.of(UserStatus.ACTIVE, UserStatus.SUSPENDED), PAGEABLE))
                .willReturn(new PageImpl<>(List.of(), PAGEABLE, 0));

        // when
        PageResponse<AdminUserListItemResponse> response = adminService.searchUsers("  ", PAGEABLE);

        // then
        assertThat(response.content()).isEmpty();
        verify(userRepository, never()).searchByEmailOrNickname(any(), any(), any());
    }

    @Test
    void should_escape_like_wildcards_when_keyword_contains_them() {
        // given
        given(userRepository.searchByEmailOrNickname("a\\_b\\%c\\\\", List.of(UserStatus.ACTIVE, UserStatus.SUSPENDED), PAGEABLE))
                .willReturn(new PageImpl<>(List.of(), PAGEABLE, 0));

        // when
        PageResponse<AdminUserListItemResponse> response = adminService.searchUsers("a_b%c\\", PAGEABLE);

        // then
        assertThat(response.content()).isEmpty();
        verify(userRepository).searchByEmailOrNickname("a\\_b\\%c\\\\", List.of(UserStatus.ACTIVE, UserStatus.SUSPENDED), PAGEABLE);
    }

    // -------------------------------------------------------------------------
    // suspendUser / unsuspendUser / withdrawUser
    // -------------------------------------------------------------------------

    @Test
    void should_delegate_suspension_with_mapped_duration_when_suspend_user() {
        // when
        adminService.suspendUser(USER_ID, new AdminUserSuspendRequest(30, ReportReason.ABUSE, "욕설"));

        // then
        verify(suspensionService).suspend(USER_ID,
                new SuspensionCommand(SuspensionDuration.DAYS_30, ReportReason.ABUSE, "욕설"));
    }

    @Test
    void should_delegate_unsuspension_when_unsuspend_user() {
        // when
        adminService.unsuspendUser(USER_ID);

        // then
        verify(suspensionService).unsuspend(USER_ID);
    }

    @Test
    void should_delegate_withdrawal_when_withdraw_user() {
        // when
        adminService.withdrawUser(USER_ID);

        // then
        verify(withdrawalService).withdraw(USER_ID);
    }

    @Test
    void should_throw_forbidden_without_withdrawing_when_withdraw_user_is_collector_bot() {
        // given
        User bot = User.builder().id(USER_ID).role(UserRole.USER).status(UserStatus.ACTIVE)
                .provider("service").providerId("collector-bot").build();
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(bot));

        // when & then
        assertThatThrownBy(() -> adminService.withdrawUser(USER_ID))
                .isInstanceOf(BotAccountProtectedException.class);
        verify(withdrawalService, never()).withdraw(any());
    }

    // -------------------------------------------------------------------------
    // deleteUserProfileImage
    // -------------------------------------------------------------------------

    @Test
    void should_remove_profile_image_when_admin_deletes_user_profile_image() {
        // given
        User user = User.builder().id(USER_ID).role(UserRole.USER).status(UserStatus.SUSPENDED)
                .provider("google").providerId("google-1").build();
        given(userRepository.findByIdForUpdate(USER_ID)).willReturn(Optional.of(user));

        // when
        adminService.deleteUserProfileImage(USER_ID);

        // then
        verify(profileImageService).remove(user);
    }

    @Test
    void should_throw_user_not_found_when_admin_deletes_profile_image_of_withdrawn_user() {
        // given
        User user = User.builder().id(USER_ID).role(UserRole.USER).status(UserStatus.INACTIVE)
                .provider("google").providerId("withdrawn:10").build();
        given(userRepository.findByIdForUpdate(USER_ID)).willReturn(Optional.of(user));

        // when & then
        assertThatThrownBy(() -> adminService.deleteUserProfileImage(USER_ID))
                .isInstanceOf(UserNotFoundException.class);
        verify(profileImageService, never()).remove(any());
    }
}
