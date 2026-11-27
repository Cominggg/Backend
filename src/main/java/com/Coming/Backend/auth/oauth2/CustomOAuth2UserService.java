package com.Coming.Backend.auth.oauth2;

import com.Coming.Backend.auth.exception.RejoinRestrictedException;
import com.Coming.Backend.auth.exception.UserSuspendedException;
import com.Coming.Backend.auth.service.SocialUserService;
import com.Coming.Backend.auth.service.SocialUserService.SocialUser;
import com.Coming.Backend.common.exception.ErrorCode;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class CustomOAuth2UserService extends DefaultOAuth2UserService {

    private final SocialUserService socialUserService;

    @Override
    public OAuth2User loadUser(OAuth2UserRequest userRequest) throws OAuth2AuthenticationException {
        OAuth2User oAuth2User = super.loadUser(userRequest);
        String provider = userRequest.getClientRegistration().getRegistrationId();
        return toCustomOAuth2User(provider, oAuth2User.getAttributes());
    }

    /**
     * 제공자 응답 attributes로 회원을 조회·생성한다. 정지 계정·재가입 제한은 OAuth2FailureHandler가 처리하도록
     * 해당 에러 코드의 OAuth2AuthenticationException으로 변환한다.
     */
    CustomOAuth2User toCustomOAuth2User(String provider, Map<String, Object> attributes) {
        OAuth2UserInfo userInfo = resolveUserInfo(provider, attributes);
        try {
            SocialUser result = socialUserService.findOrCreate(provider, userInfo);
            return new CustomOAuth2User(result.user(), attributes, result.isNewUser());
        } catch (UserSuspendedException | RejoinRestrictedException e) {
            // 정지 기간·사유, 재가입 가능 시점은 OAuth2FailureHandler가 cause에서 꺼내 리다이렉트 쿼리로 전달한다.
            ErrorCode errorCode = e.getErrorCode();
            throw new OAuth2AuthenticationException(new OAuth2Error(errorCode.name()), errorCode.getMessage(), e);
        }
    }

    private OAuth2UserInfo resolveUserInfo(String provider, Map<String, Object> attributes) {
        return switch (provider) {
            case "google" -> new GoogleOAuth2UserInfo(attributes);
            case "kakao" -> new KakaoOAuth2UserInfo(attributes);
            default -> throw new OAuth2AuthenticationException("Unsupported provider: " + provider);
        };
    }
}
