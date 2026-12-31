package com.Coming.Backend.common.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public enum ErrorCode {

    // Auth
    INVALID_TOKEN(HttpStatus.UNAUTHORIZED, "유효하지 않은 토큰입니다."),
    EXPIRED_TOKEN(HttpStatus.UNAUTHORIZED, "만료된 토큰입니다."),
    REFRESH_TOKEN_EXPIRED(HttpStatus.UNAUTHORIZED, "만료된 Refresh Token입니다."),
    REFRESH_TOKEN_INVALID(HttpStatus.UNAUTHORIZED, "유효하지 않은 Refresh Token입니다."),
    SOCIAL_TOKEN_INVALID(HttpStatus.UNAUTHORIZED, "유효하지 않은 소셜 로그인 토큰입니다."),
    SOCIAL_PROVIDER_UNAVAILABLE(HttpStatus.BAD_GATEWAY, "소셜 로그인 제공자에 일시적으로 연결할 수 없습니다."),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "인증이 필요합니다."),
    FORBIDDEN(HttpStatus.FORBIDDEN, "접근 권한이 없습니다."),

    // User
    USER_NOT_FOUND(HttpStatus.NOT_FOUND, "존재하지 않는 사용자입니다."),
    USER_SUSPENDED(HttpStatus.FORBIDDEN, "정지된 계정입니다."),
    REJOIN_RESTRICTED(HttpStatus.FORBIDDEN, "이용 정지 기간 중 탈퇴한 계정은 일정 기간 다시 가입할 수 없습니다."),
    INVALID_FILE_TYPE(HttpStatus.BAD_REQUEST, "허용되지 않는 파일 형식입니다."),
    FILE_TOO_LARGE(HttpStatus.BAD_REQUEST, "파일 크기가 5MB를 초과합니다."),
    NICKNAME_TOO_LONG(HttpStatus.BAD_REQUEST, "닉네임은 20자를 초과할 수 없습니다."),
    NICKNAME_DUPLICATE(HttpStatus.CONFLICT, "이미 사용 중인 닉네임입니다."),
    TERMS_NOT_AGREED(HttpStatus.BAD_REQUEST, "필수 약관에 동의해야 합니다."),
    BIRTH_YEAR_REQUIRED(HttpStatus.BAD_REQUEST, "생년은 필수입니다."),
    NICKNAME_REQUIRED(HttpStatus.BAD_REQUEST, "닉네임은 필수입니다."),
    PROFILE_IMAGE_INVALID(HttpStatus.BAD_REQUEST, "프로필 사진으로 쓸 수 없는 이미지입니다. 사진을 다시 올려주세요."),

    // Artist
    ARTIST_NOT_FOUND(HttpStatus.NOT_FOUND, "존재하지 않는 아티스트입니다."),
    ALREADY_FOLLOWING(HttpStatus.CONFLICT, "이미 팔로우한 아티스트입니다."),
    NOT_FOLLOWING(HttpStatus.BAD_REQUEST, "팔로우하지 않은 아티스트입니다."),

    // Concert
    CONCERT_NOT_FOUND(HttpStatus.NOT_FOUND, "존재하지 않는 공연입니다."),
    CONCERT_NOT_PENDING(HttpStatus.BAD_REQUEST, "PENDING 상태의 공연이 아닙니다."),
    CONCERT_IS_PENDING(HttpStatus.BAD_REQUEST, "PENDING 상태의 공연은 이 작업을 수행할 수 없습니다."),
    CONCERT_ARTIST_ALREADY_EXISTS(HttpStatus.CONFLICT, "이미 매핑된 아티스트입니다."),
    CONCERT_ARTIST_NOT_FOUND(HttpStatus.NOT_FOUND, "해당 공연에 매핑되지 않은 아티스트입니다."),
    ALREADY_IN_CALENDAR(HttpStatus.CONFLICT, "이미 캘린더에 추가된 공연입니다."),
    NOT_IN_CALENDAR(HttpStatus.BAD_REQUEST, "캘린더에 없는 공연입니다."),
    CONCERT_ALREADY_EXISTS(HttpStatus.CONFLICT, "이미 존재하는 공연입니다."),
    CONCERT_POSTER_INVALID(HttpStatus.BAD_REQUEST, "포스터로 쓸 수 없는 이미지입니다. 포스터를 다시 올려주세요."),
    CONCERT_NOT_ENDED(HttpStatus.BAD_REQUEST, "공연 종료 후 별점을 등록할 수 있습니다."),
    SETLIST_TEMPORARILY_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "셋리스트를 일시적으로 불러올 수 없습니다. 잠시 후 다시 시도해주세요."),

    // Release
    RELEASE_NOT_FOUND(HttpStatus.NOT_FOUND, "존재하지 않는 릴리즈입니다."),

    // Inquiry
    INQUIRY_NOT_FOUND(HttpStatus.NOT_FOUND, "존재하지 않는 문의입니다."),
    INQUIRY_ALREADY_PENDING(HttpStatus.CONFLICT, "이미 처리 중인 문의가 존재합니다."),
    INVALID_INQUIRY_STATUS(HttpStatus.BAD_REQUEST, "변경 불가능한 문의 상태입니다."),
    TARGET_NOT_FOUND(HttpStatus.NOT_FOUND, "존재하지 않는 대상입니다."),

    // Content (게시글·공지사항 본문)
    CONTENT_TOO_LONG(HttpStatus.BAD_REQUEST, "본문은 10000자를 초과할 수 없습니다."),
    CONTENT_INVALID_FORMAT(HttpStatus.BAD_REQUEST, "허용되지 않는 본문 형식입니다."),
    CONTENT_IMAGE_INVALID(HttpStatus.BAD_REQUEST, "본문에 넣을 수 없는 사진입니다. 사진을 다시 올려주세요."),

    // Post
    POST_NOT_FOUND(HttpStatus.NOT_FOUND, "존재하지 않는 게시글입니다."),
    ALREADY_RECOMMENDED(HttpStatus.CONFLICT, "이미 추천한 게시글입니다."),
    NOT_RECOMMENDED(HttpStatus.BAD_REQUEST, "추천하지 않은 게시글입니다."),
    POST_CONCERT_TAG_HIDDEN(HttpStatus.BAD_REQUEST, "공개되지 않은 공연은 태그할 수 없습니다."),
    POST_COVER_CONCERT_NOT_TAGGED(HttpStatus.BAD_REQUEST, "대표 공연은 게시글에 태그한 공연 중에서 선택해야 합니다."),

    // Comment
    COMMENT_NOT_FOUND(HttpStatus.NOT_FOUND, "존재하지 않는 댓글입니다."),
    INVALID_REPLY_DEPTH(HttpStatus.BAD_REQUEST, "답글에는 답글을 작성할 수 없습니다."),
    ALREADY_LIKED(HttpStatus.CONFLICT, "이미 좋아요한 댓글입니다."),
    NOT_LIKED(HttpStatus.BAD_REQUEST, "좋아요하지 않은 댓글입니다."),

    // Notice
    NOTICE_NOT_FOUND(HttpStatus.NOT_FOUND, "존재하지 않는 공지사항입니다."),

    // Report
    REPORT_DETAIL_REQUIRED(HttpStatus.BAD_REQUEST, "기타 사유는 상세 내용을 입력해야 합니다."),
    REPORT_TARGET_NOT_FOUND(HttpStatus.NOT_FOUND, "존재하지 않는 신고 대상입니다."),
    REPORT_ALREADY_EXISTS(HttpStatus.CONFLICT, "이미 신고한 대상입니다."),
    REPORT_NOT_FOUND(HttpStatus.NOT_FOUND, "존재하지 않는 신고입니다."),

    // Rating
    RATING_TARGET_NOT_FOUND(HttpStatus.NOT_FOUND, "존재하지 않는 평가 대상입니다."),
    INVALID_RATING_SCORE(HttpStatus.BAD_REQUEST, "별점은 0.5~5.0 사이 0.5 단위여야 합니다."),
    RATING_NOT_FOUND(HttpStatus.NOT_FOUND, "등록된 별점이 없습니다."),

    // Upload
    UPLOAD_CONTENT_TYPE_NOT_ALLOWED(HttpStatus.BAD_REQUEST, "허용되지 않는 이미지 형식입니다. JPEG·PNG·WebP만 올릴 수 있습니다."),
    UPLOAD_SIZE_EXCEEDED(HttpStatus.BAD_REQUEST, "이미지 크기가 허용 상한을 초과합니다."),
    UPLOAD_LIMIT_EXCEEDED(HttpStatus.TOO_MANY_REQUESTS, "업로드 한도를 초과했습니다. 잠시 후 다시 시도해주세요."),
    UPLOAD_NOT_FOUND(HttpStatus.NOT_FOUND, "존재하지 않는 업로드입니다."),
    UPLOAD_OBJECT_MISSING(HttpStatus.BAD_REQUEST, "업로드한 파일을 찾을 수 없습니다. 파일을 먼저 올려주세요."),
    UPLOAD_NOT_OPEN(HttpStatus.FORBIDDEN, "사진 올리기는 아직 열리지 않았습니다."),
    UPLOAD_STORAGE_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "이미지 저장소에 일시적으로 연결할 수 없습니다. 잠시 후 다시 시도해주세요."),

    // Pipeline
    PIPELINE_NOT_FOUND(HttpStatus.NOT_FOUND, "Data 파이프라인에서 해당 리소스를 찾을 수 없습니다."),
    PIPELINE_CONFLICT(HttpStatus.CONFLICT, "이미 처리 중인 수집 요청입니다. 잠시 후 다시 확인해주세요."),
    PIPELINE_SERVER_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "Data 파이프라인 서버 오류가 발생했습니다."),
    PIPELINE_TIMEOUT(HttpStatus.GATEWAY_TIMEOUT, "Data 파이프라인 응답이 지연되고 있습니다. 잠시 후 다시 확인해주세요."),

    // Policy
    POLICY_VERSION_DUPLICATE(HttpStatus.CONFLICT, "이미 등록된 정책 버전입니다."),
    POLICY_NOT_FOUND(HttpStatus.NOT_FOUND, "존재하지 않는 정책입니다."),

    // Common
    RATE_LIMIT_EXCEEDED(HttpStatus.TOO_MANY_REQUESTS, "요청이 너무 많습니다. 잠시 후 다시 시도해주세요."),
    INVALID_INPUT(HttpStatus.BAD_REQUEST, "잘못된 입력값입니다."),
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "지원하지 않는 요청 방식입니다."),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "서버 오류가 발생했습니다.");

    private final HttpStatus status;
    private final String message;

    ErrorCode(HttpStatus status, String message) {
        this.status = status;
        this.message = message;
    }
}
