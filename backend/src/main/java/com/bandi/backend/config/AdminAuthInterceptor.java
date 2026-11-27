package com.bandi.backend.config;

import com.bandi.backend.repository.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/**
 * 관리자 API(/api/admin/**) 권한 확인
 * - 요청 헤더 X-User-Id 의 사용자가 관리자(ADMIN_YN = 'Y')인지 확인, 아니면 403
 * - 일반 화면에서도 쓰는 조회 API(노출 배너, 공지 조회)는 확인 대상에서 제외
 * ※ 헤더 값은 위조 가능하므로 임시 조치이며, 토큰 인증 적용 시 토큰의 사용자로 대체해야 함
 */
@Component
@RequiredArgsConstructor
public class AdminAuthInterceptor implements HandlerInterceptor {

    public static final String USER_HEADER = "X-User-Id";

    /** 일반 사용자 화면에서 호출하는 조회(GET) 전용 API */
    private static final Pattern PUBLIC_GET = Pattern.compile(
            "^/api/admin/(" +
            "banners/display/[^/]+" +                       // 메인 배너 슬라이더
            "|banners/[A-Za-z][A-Za-z0-9_]*" +               // 위치코드별 배너 단건
            "|notices/active" +                             // 홈·공지 목록
            "|notices/\\d+" +                               // 공지 상세
            ")/?$");

    private final UserRepository userRepository;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        String method = request.getMethod();
        if (HttpMethod.OPTIONS.matches(method)) return true;

        String path = request.getRequestURI().substring(request.getContextPath().length());
        if (HttpMethod.GET.matches(method) && PUBLIC_GET.matcher(path).matches()) return true;

        String userId = request.getHeader(USER_HEADER);
        boolean isAdmin = userId != null && !userId.isBlank()
                && userRepository.findById(userId.trim())
                        .map(u -> "Y".equals(u.getAdminYn()))
                        .orElse(false);
        if (isAdmin) return true;

        response.setStatus(HttpStatus.FORBIDDEN.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write("{\"message\":\"관리자 권한이 없습니다.\"}");
        return false;
    }
}
