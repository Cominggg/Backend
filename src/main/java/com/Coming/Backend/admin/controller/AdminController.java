package com.Coming.Backend.admin.controller;

import com.Coming.Backend.admin.dto.AdminArtistCollectRequest;
import com.Coming.Backend.admin.dto.AdminArtistDetailResponse;
import com.Coming.Backend.admin.dto.AdminArtistUpdateRequest;
import com.Coming.Backend.admin.dto.AdminConcertArtistAssignRequest;
import com.Coming.Backend.admin.dto.AdminArtistSearchResult;
import com.Coming.Backend.admin.dto.AdminConcertDetailResponse;
import com.Coming.Backend.admin.dto.AdminExcludedConcertResponse;
import com.Coming.Backend.admin.dto.AdminConcertCollectRequest;
import com.Coming.Backend.admin.dto.AdminConcertCreateRequest;
import com.Coming.Backend.admin.dto.AdminConcertCreateResponse;
import com.Coming.Backend.admin.dto.AdminUserListItemResponse;
import com.Coming.Backend.admin.dto.AdminUserSuspendRequest;
import com.Coming.Backend.admin.dto.DataArtistSearchResult;
import com.Coming.Backend.admin.dto.DataConcertSearchResult;
import com.Coming.Backend.admin.dto.PipelineArtistCollectResult;
import com.Coming.Backend.admin.dto.PipelineConcertCollectResult;
import com.Coming.Backend.admin.dto.PipelineSetlistCollectResult;
import com.Coming.Backend.admin.dto.AdminConcertStateUpdateRequest;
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
import com.Coming.Backend.admin.service.AdminService;
import com.Coming.Backend.auth.bot.BotApiKeyAuthenticationFilter;
import com.Coming.Backend.common.response.PageResponse;
import com.Coming.Backend.inquiry.entity.InquiryStatus;
import com.Coming.Backend.inquiry.entity.InquiryType;
import com.Coming.Backend.report.entity.ReportStatus;
import com.Coming.Backend.report.entity.ReportTargetType;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import java.util.List;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Admin")
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {

    private final AdminService adminService;

    @Operation(summary = "DB 아티스트 검색")
    @GetMapping("/artists")
    public ResponseEntity<PageResponse<AdminArtistSearchResult>> searchLocalArtists(
            @RequestParam String name,
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(adminService.searchLocalArtists(name, pageable));
    }

    @Operation(summary = "어드민 아티스트 단건 조회")
    @ApiResponse(responseCode = "404", description = "ARTIST_NOT_FOUND")
    @GetMapping("/artists/{id}")
    public ResponseEntity<AdminArtistDetailResponse> getAdminArtist(@PathVariable Long id) {
        return ResponseEntity.ok(adminService.getAdminArtist(id));
    }

    @Operation(summary = "아티스트 정보 수정")
    @ApiResponse(responseCode = "404", description = "ARTIST_NOT_FOUND")
    @PutMapping("/artists/{id}")
    public ResponseEntity<Void> updateArtist(
            @PathVariable Long id,
            @RequestBody @Valid AdminArtistUpdateRequest request) {
        adminService.updateArtist(id, request);
        return ResponseEntity.ok().build();
    }

    @Operation(summary = "전체 문의 목록 조회")
    @GetMapping("/inquiries")
    public ResponseEntity<PageResponse<AdminInquiryListItemResponse>> getInquiries(
            @RequestParam(required = false) InquiryType type,
            @RequestParam(required = false) InquiryStatus status,
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(adminService.getInquiries(type, status, pageable));
    }

    @Operation(summary = "문의 상세 조회")
    @ApiResponse(responseCode = "404", description = "INQUIRY_NOT_FOUND")
    @GetMapping("/inquiries/{id}")
    public ResponseEntity<AdminInquiryDetailResponse> getInquiryDetail(@PathVariable Long id) {
        return ResponseEntity.ok(adminService.getInquiryDetail(id));
    }

    @Operation(summary = "문의 처리 상태 변경")
    @ApiResponse(responseCode = "404", description = "INQUIRY_NOT_FOUND")
    @PatchMapping("/inquiries/{id}/status")
    public ResponseEntity<Void> updateInquiryStatus(
            @PathVariable Long id,
            @RequestBody @Valid AdminInquiryStatusUpdateRequest request) {
        adminService.updateInquiryStatus(id, request);
        return ResponseEntity.ok().build();
    }

    @Operation(summary = "전체 공지사항 목록 조회")
    @GetMapping("/notices")
    public ResponseEntity<PageResponse<AdminNoticeListItemResponse>> getNotices(
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(adminService.getNotices(pageable));
    }

    @Operation(summary = "공지사항 상세 조회 (비활성 포함)")
    @ApiResponse(responseCode = "404", description = "NOTICE_NOT_FOUND")
    @GetMapping("/notices/{id}")
    public ResponseEntity<AdminNoticeDetailResponse> getAdminNotice(@PathVariable Long id) {
        return ResponseEntity.ok(adminService.getAdminNotice(id));
    }

    @Operation(summary = "공지사항 작성")
    @ApiResponse(responseCode = "400", description = "CONTENT_INVALID_FORMAT · CONTENT_TOO_LONG · CONTENT_IMAGE_INVALID")
    @PostMapping("/notices")
    public ResponseEntity<AdminNoticeCreateResponse> createNotice(
            @AuthenticationPrincipal Long adminId,
            @RequestBody @Valid AdminNoticeCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(adminService.createNotice(adminId, request));
    }

    @Operation(summary = "공지사항 수정")
    @ApiResponse(responseCode = "400", description = "CONTENT_INVALID_FORMAT · CONTENT_TOO_LONG · CONTENT_IMAGE_INVALID")
    @ApiResponse(responseCode = "404", description = "NOTICE_NOT_FOUND")
    @PatchMapping("/notices/{id}")
    public ResponseEntity<Void> updateNotice(
            @AuthenticationPrincipal Long adminId,
            @PathVariable Long id,
            @RequestBody @Valid AdminNoticeUpdateRequest request) {
        adminService.updateNotice(adminId, id, request);
        return ResponseEntity.ok().build();
    }

    @Operation(summary = "공지사항 삭제")
    @ApiResponse(responseCode = "404", description = "NOTICE_NOT_FOUND")
    @DeleteMapping("/notices/{id}")
    public ResponseEntity<Void> deleteNotice(@PathVariable Long id) {
        adminService.deleteNotice(id);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "전체 신고 목록 조회")
    @GetMapping("/reports")
    public ResponseEntity<PageResponse<AdminReportListItemResponse>> getReports(
            @RequestParam(required = false) ReportTargetType targetType,
            @RequestParam(required = false) ReportStatus status,
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(adminService.getReports(targetType, status, pageable));
    }

    @Operation(summary = "신고 상세 조회")
    @ApiResponse(responseCode = "404", description = "REPORT_NOT_FOUND")
    @GetMapping("/reports/{id}")
    public ResponseEntity<AdminReportDetailResponse> getReportDetail(@PathVariable Long id) {
        return ResponseEntity.ok(adminService.getReportDetail(id));
    }

    @Operation(summary = "신고 처리 상태 변경 (deleteTarget=true 시 대상 게시글·댓글 강제 삭제)")
    @ApiResponse(responseCode = "404", description = "REPORT_NOT_FOUND")
    @PatchMapping("/reports/{id}/status")
    public ResponseEntity<Void> updateReportStatus(
            @PathVariable Long id,
            @RequestBody @Valid AdminReportStatusUpdateRequest request) {
        adminService.updateReportStatus(id, request);
        return ResponseEntity.ok().build();
    }

    @Operation(summary = "회원 검색 (이메일·닉네임, 탈퇴 회원 제외)")
    @GetMapping("/users")
    public ResponseEntity<PageResponse<AdminUserListItemResponse>> searchUsers(
            @RequestParam(required = false) String keyword,
            @PageableDefault(size = 20, sort = "id") Pageable pageable) {
        return ResponseEntity.ok(adminService.searchUsers(keyword, pageable));
    }

    @Operation(summary = "회원 정지 (days: 7 | 30 | null=영구)")
    @ApiResponse(responseCode = "400", description = "INVALID_INPUT")
    @ApiResponse(responseCode = "404", description = "USER_NOT_FOUND")
    @PostMapping("/users/{id}/suspension")
    public ResponseEntity<Void> suspendUser(
            @PathVariable Long id,
            @RequestBody @Valid AdminUserSuspendRequest request) {
        adminService.suspendUser(id, request);
        return ResponseEntity.ok().build();
    }

    @Operation(summary = "회원 정지 해제")
    @ApiResponse(responseCode = "404", description = "USER_NOT_FOUND")
    @DeleteMapping("/users/{id}/suspension")
    public ResponseEntity<Void> unsuspendUser(@PathVariable Long id) {
        adminService.unsuspendUser(id);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "회원 대리 탈퇴")
    @ApiResponse(responseCode = "404", description = "USER_NOT_FOUND")
    @DeleteMapping("/users/{id}")
    public ResponseEntity<Void> withdrawUser(@PathVariable Long id) {
        adminService.withdrawUser(id);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "회원 프로필 사진 삭제")
    @ApiResponse(responseCode = "404", description = "USER_NOT_FOUND")
    @DeleteMapping("/users/{id}/profile-image")
    public ResponseEntity<Void> deleteUserProfileImage(@PathVariable Long id) {
        adminService.deleteUserProfileImage(id);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "EXCLUDED 공연 목록 조회")
    @GetMapping("/concerts/excluded")
    public ResponseEntity<PageResponse<AdminExcludedConcertResponse>> getExcludedConcerts(
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(adminService.getExcludedConcerts(pageable));
    }

    @Operation(summary = "PENDING 공연 목록 조회")
    @GetMapping("/concerts/pending")
    public ResponseEntity<PageResponse<AdminPendingConcertResponse>> getPendingConcerts(
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(adminService.getPendingConcerts(pageable));
    }

    @Operation(summary = "어드민 공연 단건 조회")
    @ApiResponse(responseCode = "404", description = "CONCERT_NOT_FOUND")
    @GetMapping("/concerts/{id}")
    public ResponseEntity<AdminConcertDetailResponse> getAdminConcert(@PathVariable Long id) {
        return ResponseEntity.ok(adminService.getAdminConcert(id));
    }

    @Operation(summary = "공연 직접 등록")
    @ApiResponse(responseCode = "400", description = "INVALID_INPUT · CONCERT_POSTER_INVALID")
    @ApiResponse(responseCode = "409", description = "CONCERT_ALREADY_EXISTS")
    @PostMapping("/concerts")
    public ResponseEntity<AdminConcertCreateResponse> createConcert(
            @AuthenticationPrincipal Long adminId,
            @RequestBody @Valid AdminConcertCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(adminService.createConcert(adminId, request));
    }

    @Operation(summary = "공연 정보 수정")
    @ApiResponse(responseCode = "400", description = "INVALID_INPUT · CONCERT_POSTER_INVALID")
    @ApiResponse(responseCode = "404", description = "CONCERT_NOT_FOUND")
    @PutMapping("/concerts/{id}")
    public ResponseEntity<Void> updateConcert(
            @AuthenticationPrincipal Long adminId,
            @PathVariable Long id,
            @RequestBody @Valid AdminConcertUpdateRequest request) {
        adminService.updateConcert(adminId, id, request);
        return ResponseEntity.ok().build();
    }

    @Operation(summary = "공연 상태 강제 변경")
    @ApiResponse(responseCode = "404", description = "CONCERT_NOT_FOUND")
    @PutMapping("/concerts/{id}/state")
    public ResponseEntity<Void> forceChangeConcertState(
            @PathVariable Long id,
            @RequestBody @Valid AdminConcertStateUpdateRequest request) {
        adminService.forceChangeConcertState(id, request);
        return ResponseEntity.ok().build();
    }

    @Operation(summary = "PENDING 공연 승인")
    @ApiResponse(responseCode = "404", description = "CONCERT_NOT_FOUND")
    @ApiResponse(responseCode = "400", description = "CONCERT_NOT_PENDING")
    @PutMapping("/concerts/{id}/approve")
    public ResponseEntity<Void> approveConcert(
            @PathVariable Long id,
            @RequestBody(required = false) @Valid AdminConcertApproveRequest request) {
        adminService.approveConcert(id, request);
        return ResponseEntity.ok().build();
    }

    @Operation(summary = "PENDING 공연 거절")
    @ApiResponse(responseCode = "404", description = "CONCERT_NOT_FOUND")
    @ApiResponse(responseCode = "400", description = "CONCERT_NOT_PENDING")
    @PutMapping("/concerts/{id}/reject")
    public ResponseEntity<Void> rejectConcert(@PathVariable Long id) {
        adminService.rejectConcert(id);
        return ResponseEntity.ok().build();
    }

    @Operation(summary = "PENDING 공연 후보 아티스트 추가")
    @ApiResponse(responseCode = "400", description = "CONCERT_NOT_PENDING")
    @ApiResponse(responseCode = "404", description = "CONCERT_NOT_FOUND / ARTIST_NOT_FOUND")
    @ApiResponse(responseCode = "409", description = "CONCERT_ARTIST_ALREADY_EXISTS")
    @PostMapping("/concerts/{id}/candidates")
    public ResponseEntity<Void> assignCandidateToConcert(
            @PathVariable Long id,
            @RequestBody @Valid AdminConcertArtistAssignRequest request) {
        adminService.assignCandidateToConcert(id, request.artistId());
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }

    @Operation(summary = "PENDING 공연 후보 아티스트 제거")
    @ApiResponse(responseCode = "400", description = "CONCERT_NOT_PENDING")
    @ApiResponse(responseCode = "404", description = "CONCERT_NOT_FOUND / ARTIST_NOT_FOUND / CONCERT_ARTIST_NOT_FOUND")
    @DeleteMapping("/concerts/{id}/candidates/{artistId}")
    public ResponseEntity<Void> removeCandidateFromConcert(
            @PathVariable Long id,
            @PathVariable Long artistId) {
        adminService.removeCandidateFromConcert(id, artistId);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "확정 공연 아티스트 직접 지정")
    @ApiResponse(responseCode = "400", description = "CONCERT_IS_PENDING")
    @ApiResponse(responseCode = "404", description = "CONCERT_NOT_FOUND / ARTIST_NOT_FOUND")
    @ApiResponse(responseCode = "409", description = "CONCERT_ARTIST_ALREADY_EXISTS")
    @PostMapping("/concerts/{id}/artists")
    public ResponseEntity<Void> assignArtistToConcert(
            @PathVariable Long id,
            @RequestBody @Valid AdminConcertArtistAssignRequest request) {
        adminService.assignArtistToConcert(id, request.artistId());
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }

    @Operation(summary = "확정 공연 아티스트 매핑 제거")
    @ApiResponse(responseCode = "400", description = "CONCERT_IS_PENDING")
    @ApiResponse(responseCode = "404", description = "CONCERT_NOT_FOUND / ARTIST_NOT_FOUND / CONCERT_ARTIST_NOT_FOUND")
    @DeleteMapping("/concerts/{id}/artists/{artistId}")
    public ResponseEntity<Void> removeArtistFromConcert(
            @PathVariable Long id,
            @PathVariable Long artistId) {
        adminService.removeArtistFromConcert(id, artistId);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Data 파이프라인 아티스트 검색")
    @ApiResponse(responseCode = "504", description = "PIPELINE_TIMEOUT")
    @GetMapping("/data/search/artists")
    public ResponseEntity<List<DataArtistSearchResult>> searchArtists(@RequestParam String name) {
        return ResponseEntity.ok(adminService.searchArtists(name));
    }

    @Operation(summary = "Data 파이프라인 공연 검색")
    @ApiResponse(responseCode = "504", description = "PIPELINE_TIMEOUT")
    @GetMapping("/data/search/concerts")
    public ResponseEntity<List<DataConcertSearchResult>> searchConcerts(@RequestParam String title) {
        return ResponseEntity.ok(adminService.searchConcerts(title));
    }

    @Operation(summary = "MBID 기반 아티스트 동기 수집")
    @ApiResponse(responseCode = "404", description = "PIPELINE_NOT_FOUND")
    @ApiResponse(responseCode = "409", description = "PIPELINE_CONFLICT")
    @ApiResponse(responseCode = "504", description = "PIPELINE_TIMEOUT")
    @PostMapping("/data/collect/artists")
    public ResponseEntity<PipelineArtistCollectResult> collectArtist(
            Authentication authentication, @RequestBody @Valid AdminArtistCollectRequest request) {
        boolean isBot = BotApiKeyAuthenticationFilter.isBot(authentication);
        return ResponseEntity.ok(adminService.collectArtist(request, isBot));
    }

    @Operation(summary = "KOPIS ID 기반 공연 동기 수집")
    @ApiResponse(responseCode = "404", description = "PIPELINE_NOT_FOUND")
    @ApiResponse(responseCode = "409", description = "PIPELINE_CONFLICT")
    @ApiResponse(responseCode = "504", description = "PIPELINE_TIMEOUT")
    @PostMapping("/data/collect/concerts")
    public ResponseEntity<PipelineConcertCollectResult> collectConcert(@RequestBody @Valid AdminConcertCollectRequest request) {
        return ResponseEntity.ok(adminService.collectConcert(request));
    }

    @Operation(summary = "Data 파이프라인 아티스트 릴리즈 수집 트리거")
    @ApiResponse(responseCode = "404", description = "PIPELINE_NOT_FOUND")
    @ApiResponse(responseCode = "409", description = "PIPELINE_CONFLICT")
    @ApiResponse(responseCode = "504", description = "PIPELINE_TIMEOUT")
    @PostMapping("/data/collect/artists/{id}/releases")
    public ResponseEntity<Void> triggerArtistReleases(@PathVariable Long id) {
        adminService.triggerArtistReleases(id);
        return ResponseEntity.ok().build();
    }

    @Operation(summary = "공연 셋리스트 동기 수집")
    @ApiResponse(responseCode = "404", description = "PIPELINE_NOT_FOUND")
    @ApiResponse(responseCode = "409", description = "PIPELINE_CONFLICT")
    @ApiResponse(responseCode = "504", description = "PIPELINE_TIMEOUT")
    @PostMapping("/data/collect/concerts/{id}/setlist")
    public ResponseEntity<PipelineSetlistCollectResult> triggerConcertSetlist(@PathVariable Long id) {
        return ResponseEntity.ok(adminService.triggerConcertSetlist(id));
    }
}
