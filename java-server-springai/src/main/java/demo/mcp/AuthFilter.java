package demo.mcp;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Map;

/**
 * 認證：token 錯就喺入到 MCP 之前直接回 401。
 *
 * 手寫版喺 McpController 第一行做呢件事；
 * Spring AI 版冇 controller，所以改用 servlet filter。
 * 真系統會用 Spring Security + OAuth2，呢度用假 token 方便學習。
 */
@Component
public class AuthFilter extends OncePerRequestFilter {

    static final Map<String, String> TOKENS = Map.of(
            "token-alice", "alice",
            "token-bob", "bob"
    );

    /** 由 Authorization header 搵返用戶；搵唔到回 null */
    static String userFromHeader(String authHeader) {
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return null;
        }
        return TOKENS.get(authHeader.substring("Bearer ".length()).trim());
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/mcp");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (userFromHeader(request.getHeader("Authorization")) == null) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType("text/plain;charset=UTF-8");
            response.getWriter().write("未登入或 token 錯誤");
            return;
        }
        chain.doFilter(request, response);
    }
}
