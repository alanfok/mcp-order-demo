package demo.mcp;

import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.server.transport.WebMvcStatelessServerTransport;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Map;

/**
 * 將「邊個用戶」傳入 tool。
 *
 * Spring AI 自動處理 /mcp，tool method 收唔到 HTTP header。
 * 所以我哋自己提供 transport bean（Spring AI 嘅預設 bean 有 @ConditionalOnMissingBean，會讓位），
 * 加一個 contextExtractor：每個 request 讀 Authorization header，將 user 放入 McpTransportContext。
 * Tool method 加一個 McpTransportContext 參數，就攞得返 user。
 */
@Configuration
public class McpTransportConfig {

    @Bean
    public WebMvcStatelessServerTransport webMvcStatelessServerTransport() {
        return WebMvcStatelessServerTransport.builder()
                .messageEndpoint("/mcp")
                .contextExtractor(request -> {
                    String user = AuthFilter.userFromHeader(
                            request.headers().firstHeader("Authorization"));
                    return user == null
                            ? McpTransportContext.EMPTY
                            : McpTransportContext.create(Map.of("user", user));
                })
                .build();
    }
}
