package com.Coming.Backend.common.exception;

import com.Coming.Backend.auth.exception.InvalidTokenException;
import com.Coming.Backend.auth.exception.RejoinRestrictedException;
import com.Coming.Backend.auth.exception.UserSuspendedException;
import com.Coming.Backend.common.discord.DiscordNotifier;
import com.Coming.Backend.concert.exception.ConcertNotFoundException;
import com.Coming.Backend.report.entity.ReportReason;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.core.PropertyReferenceException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class GlobalExceptionHandlerTest {

    @InjectMocks
    private GlobalExceptionHandler handler;

    @Mock
    private DiscordNotifier discordNotifier;

    @Mock
    private HttpServletRequest request;

    @Mock
    private MethodArgumentNotValidException validationException;

    @Mock
    private BindingResult bindingResult;

    @Test
    void should_return_error_response_when_business_exception_thrown() {
        // given
        BusinessException exception = new ConcertNotFoundException();

        // when
        ResponseEntity<ErrorResponse> response = handler.handleBusinessException(exception, request);

        // then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().code()).isEqualTo("CONCERT_NOT_FOUND");
        assertThat(response.getBody().message()).isEqualTo(ErrorCode.CONCERT_NOT_FOUND.getMessage());
        then(discordNotifier).should(never()).notifyFourXx(request, ErrorCode.CONCERT_NOT_FOUND);
    }

    @Test
    void should_notify_discord_when_alertable_business_exception_thrown() {
        // given
        BusinessException exception = new BusinessException(ErrorCode.USER_SUSPENDED) {};

        // when
        handler.handleBusinessException(exception, request);

        // then
        then(discordNotifier).should().notifyFourXx(request, ErrorCode.USER_SUSPENDED);
    }

    @Test
    void should_return_suspension_period_and_reason_and_notify_discord_when_user_suspended_exception_thrown() {
        // given
        LocalDateTime until = LocalDateTime.of(2026, 11, 5, 12, 0, 0);
        UserSuspendedException exception = new UserSuspendedException(until, ReportReason.SPAM);

        // when
        ResponseEntity<UserSuspendedErrorResponse> response = handler.handleUserSuspended(exception, request);

        // then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().code()).isEqualTo("USER_SUSPENDED");
        assertThat(response.getBody().message()).isEqualTo(ErrorCode.USER_SUSPENDED.getMessage());
        assertThat(response.getBody().suspendedUntil()).isEqualTo(until);
        assertThat(response.getBody().reason()).isEqualTo(ReportReason.SPAM);
        then(discordNotifier).should().notifyFourXx(request, ErrorCode.USER_SUSPENDED);
    }

    @Test
    void should_serialize_suspended_until_without_offset_and_fraction_when_user_suspended_response_written() {
        // given
        UserSuspendedErrorResponse body = UserSuspendedErrorResponse.of(
                new UserSuspendedException(LocalDateTime.of(2026, 11, 5, 12, 0, 0, 123_000_000), ReportReason.SPAM));

        // when
        String json = JsonMapper.builder().build().writeValueAsString(body);

        // then
        assertThat(json).isEqualTo("{\"code\":\"USER_SUSPENDED\",\"message\":\"정지된 계정입니다.\","
                + "\"suspendedUntil\":\"2026-11-05T12:00:00\",\"reason\":\"SPAM\"}");
    }

    @Test
    void should_serialize_null_suspended_until_when_suspension_is_permanent() {
        // given
        UserSuspendedErrorResponse body = UserSuspendedErrorResponse.of(
                new UserSuspendedException(null, ReportReason.ILLEGAL));

        // when
        String json = JsonMapper.builder().build().writeValueAsString(body);

        // then
        assertThat(json).contains("\"suspendedUntil\":null");
    }

    @Test
    void should_return_rejoin_available_at_and_notify_discord_when_rejoin_restricted_exception_thrown() {
        // given
        LocalDateTime rejoinAvailableAt = LocalDateTime.of(2026, 12, 27, 9, 0, 0);
        RejoinRestrictedException exception = new RejoinRestrictedException(rejoinAvailableAt);

        // when
        ResponseEntity<RejoinRestrictedErrorResponse> response = handler.handleRejoinRestricted(exception, request);

        // then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().code()).isEqualTo("REJOIN_RESTRICTED");
        assertThat(response.getBody().message()).isEqualTo(ErrorCode.REJOIN_RESTRICTED.getMessage());
        assertThat(response.getBody().rejoinAvailableAt()).isEqualTo(rejoinAvailableAt);
        then(discordNotifier).should().notifyFourXx(request, ErrorCode.REJOIN_RESTRICTED);
    }

    @Test
    void should_not_notify_discord_when_non_alertable_business_exception_thrown() {
        // given
        BusinessException exception = new InvalidTokenException();

        // when
        handler.handleBusinessException(exception, request);

        // then
        then(discordNotifier).should(never()).notifyFourXx(request, ErrorCode.INVALID_TOKEN);
    }

    @Test
    void should_return_400_with_field_message_when_validation_exception_thrown() {
        // given
        FieldError fieldError = new FieldError("request", "title", "공백일 수 없습니다");
        given(validationException.getBindingResult()).willReturn(bindingResult);
        given(bindingResult.getFieldErrors()).willReturn(List.of(fieldError));

        // when
        ResponseEntity<ErrorResponse> response = handler.handleValidationException(validationException);

        // then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().code()).isEqualTo("INVALID_INPUT");
        assertThat(response.getBody().message()).isEqualTo("title: 공백일 수 없습니다");
    }

    @Test
    void should_return_400_with_default_message_when_no_field_errors() {
        // given
        given(validationException.getBindingResult()).willReturn(bindingResult);
        given(bindingResult.getFieldErrors()).willReturn(List.of());

        // when
        ResponseEntity<ErrorResponse> response = handler.handleValidationException(validationException);

        // then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().code()).isEqualTo("INVALID_INPUT");
        assertThat(response.getBody().message()).isEqualTo(ErrorCode.INVALID_INPUT.getMessage());
    }

    @Test
    void should_return_400_when_property_reference_exception_thrown() {
        // given
        PropertyReferenceException exception = mock(PropertyReferenceException.class);

        // when
        ResponseEntity<ErrorResponse> response = handler.handlePropertyReference(exception);

        // then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().code()).isEqualTo("INVALID_INPUT");
        assertThat(response.getBody().message()).isEqualTo(ErrorCode.INVALID_INPUT.getMessage());
    }

    @Test
    void should_return_400_without_discord_alert_when_request_body_is_not_readable() {
        // given
        HttpMessageNotReadableException exception = mock(HttpMessageNotReadableException.class);

        // when
        ResponseEntity<ErrorResponse> response = handler.handleNotReadable(exception);

        // then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().code()).isEqualTo("INVALID_INPUT");
        then(discordNotifier).shouldHaveNoInteractions();
    }

    @Test
    void should_return_400_when_type_mismatch_exception_thrown() {
        // given
        MethodArgumentTypeMismatchException exception = mock(MethodArgumentTypeMismatchException.class);

        // when
        ResponseEntity<ErrorResponse> response = handler.handleTypeMismatch(exception);

        // then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().code()).isEqualTo("INVALID_INPUT");
        assertThat(response.getBody().message()).isEqualTo(ErrorCode.INVALID_INPUT.getMessage());
    }

    @RestController
    static class WriteOnlyController {

        @PutMapping("/write-only")
        void put() {
        }

        @DeleteMapping("/write-only")
        void delete() {
        }
    }

    @Test
    void should_return_405_with_allow_header_without_discord_alert_when_method_not_supported() throws Exception {
        // when & then
        MockMvcBuilders.standaloneSetup(new WriteOnlyController())
                .setControllerAdvice(handler)
                .build()
                .perform(get("/write-only"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow", allOf(containsString("PUT"), containsString("DELETE"))))
                .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"))
                .andExpect(jsonPath("$.message").value(ErrorCode.METHOD_NOT_ALLOWED.getMessage()));
        then(discordNotifier).shouldHaveNoInteractions();
    }

    @Test
    void should_return_500_and_notify_discord_when_unhandled_exception_thrown() {
        // given
        Exception exception = new RuntimeException("unexpected error");

        // when
        ResponseEntity<ErrorResponse> response = handler.handleException(exception, request);

        // then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().code()).isEqualTo("INTERNAL_ERROR");
        then(discordNotifier).should().notifyFiveXx(request, exception);
    }
}
