package com.njivt.talent.ai.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.njivt.talent.common.config.AppProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

/**
 * T-019/T-020 验证：模型配置化切换（无硬编码 model）+ 响应解析 + 网关失败显式。
 */
class HttpLlmGatewayTest {

    private AppProperties props;
    private RestTemplate rest;
    private MockRestServiceServer server;
    private ObjectMapper mapper;

    @BeforeEach
    void setup() {
        props = new AppProperties();
        AppProperties.AiService ai = props.getAiService();
        ai.setLlmGatewayUrl("http://test/v1");
        ai.setApiKey("test-key");
        ai.setChatModel("deepseek-chat");
        ai.setEmbedModel("text-embedding-3");
        ai.setTimeoutMs(1000);
        ai.setMaxRetries(2);
        rest = new RestTemplate();
        server = MockRestServiceServer.createServer(rest);
        mapper = new ObjectMapper();
    }

    @Test
    void generate_usesConfiguredChatModel_andParsesContent() {
        HttpLlmGateway gw = new HttpLlmGateway(props, mapper, rest, new RetryPolicy(1));
        server.expect(requestTo("http://test/v1/chat/completions"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().string(containsString("deepseek-chat")))
                .andRespond(withSuccess("{\"choices\":[{\"message\":{\"content\":\"hello\"}}]}",
                        MediaType.APPLICATION_JSON));
        assertEquals("hello", gw.generate("prompt"));
        server.verify();
    }

    @Test
    void embed_usesConfiguredEmbeddingModel() {
        HttpLlmGateway gw = new HttpLlmGateway(props, mapper, rest, new RetryPolicy(1));
        server.expect(requestTo("http://test/v1/embeddings"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().string(containsString("text-embedding-3")))
                .andRespond(withSuccess("{\"data\":[{\"embedding\":[0.1,0.2,0.3]}]}",
                        MediaType.APPLICATION_JSON));
        float[] v = gw.embed("text");
        assertArrayEquals(new float[]{0.1f, 0.2f, 0.3f}, v, 0.0001f);
        server.verify();
    }

    @Test
    void generate_nonSuccessResponse_throwsGatewayException() {
        HttpLlmGateway gw = new HttpLlmGateway(props, mapper, rest, new RetryPolicy(1));
        server.expect(requestTo("http://test/v1/chat/completions"))
                .andRespond(withServerError());
        assertThrows(LlmGateway.AiGatewayException.class, () -> gw.generate("prompt"));
        server.verify();
    }

    @Test
    void generate_missingContent_throwsGatewayException() {
        HttpLlmGateway gw = new HttpLlmGateway(props, mapper, rest, new RetryPolicy(1));
        server.expect(requestTo("http://test/v1/chat/completions"))
                .andRespond(withSuccess("{\"choices\":[]}", MediaType.APPLICATION_JSON));
        assertThrows(LlmGateway.AiGatewayException.class, () -> gw.generate("prompt"));
        server.verify();
    }

    @Test
    void generate_默认使用Bearer鉴权头() {
        HttpLlmGateway gw = new HttpLlmGateway(props, mapper, rest, new RetryPolicy(1));
        server.expect(requestTo("http://test/v1/chat/completions"))
                .andExpect(header("Authorization", "Bearer test-key"))
                .andRespond(withSuccess("{\"choices\":[{\"message\":{\"content\":\"ok\"}}]}",
                        MediaType.APPLICATION_JSON));
        assertEquals("ok", gw.generate("prompt"));
        server.verify();
    }

    @Test
    void generate_小米MiMo使用api_key头且无前缀() {
        AppProperties.AiService ai = props.getAiService();
        ai.setAuthHeader("api-key");
        ai.setAuthPrefix("");
        HttpLlmGateway gw = new HttpLlmGateway(props, mapper, rest, new RetryPolicy(1));
        server.expect(requestTo("http://test/v1/chat/completions"))
                .andExpect(header("api-key", "test-key"))
                .andExpect(headerDoesNotExist("Authorization"))
                .andRespond(withSuccess("{\"choices\":[{\"message\":{\"content\":\"ok\"}}]}",
                        MediaType.APPLICATION_JSON));
        assertEquals("ok", gw.generate("prompt"));
        server.verify();
    }
}
