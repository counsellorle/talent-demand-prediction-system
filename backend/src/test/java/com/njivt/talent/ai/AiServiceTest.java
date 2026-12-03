package com.njivt.talent.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.njivt.talent.ai.gateway.LlmGateway;
import com.njivt.talent.ai.prompts.PromptRepository;
import com.njivt.talent.ai.validation.AiResultValidator;
import com.njivt.talent.ai.vector.InMemoryVectorStore;
import com.njivt.talent.ai.vector.VectorStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * T-023/T-024/T-025 验证：AiService 业务方法（模块内调用）。
 * 用受控 FakeGateway 提供模型输出，验证结构化结果与失败显式，不依赖真实大模型。
 */
class AiServiceTest {

    private FakeGateway gateway;
    private AiService service;
    private InMemoryVectorStore vectors;

    /** 受控网关：按 prompt 关键字返回预设输出。 */
    static class FakeGateway implements LlmGateway {
        String generateResponse = "{}";
        float[] embedVector = new float[]{1, 0, 0};
        String lastPrompt;
        int generateCalls = 0;

        @Override public String generate(String prompt) {
            lastPrompt = prompt;
            generateCalls++;
            return generateResponse;
        }
        @Override public float[] embed(String text) { return embedVector.clone(); }
    }

    @BeforeEach
    void setup() {
        gateway = new FakeGateway();
        PromptRepository prompts = new PromptRepository() {
            @Override public String get(String name, String version) { return "tpl:" + name; }
            @Override public String render(String name, String version, Map<String, Object> variables) {
                return "tpl:" + name + ":" + variables;
            }
        };
        AiResultValidator validator = new AiResultValidator(new ObjectMapper());
        vectors = new InMemoryVectorStore();
        service = new AiService(gateway, prompts, validator, vectors);
    }

    @Test
    void ac08_extract_returnsSkillsToolsEngineering() {
        gateway.generateResponse = "{\"skills\":[{\"name\":\"Java\",\"category\":\"SKILL\"},"
                + "{\"name\":\"Spring Boot\",\"category\":\"TOOL\"},"
                + "{\"name\":\"系统设计\",\"category\":\"ENGINEERING\"}]}";
        JsonNode result = service.extract("Java开发工程师", "负责Java后端开发");
        assertEquals(3, result.get("skills").size());
        assertTrue(gateway.lastPrompt.contains("Java开发工程师"), "模板应渲染岗位名");
    }

    @Test
    void ac08_extract_invalidOutput_throws() {
        gateway.generateResponse = "{\"skills\":[]}";
        assertThrows(Exception.class, () -> service.extract("岗位", "描述"));
    }

    @Test
    void ac12_predict_returnsStructuredConclusion() {
        gateway.generateResponse = "{\"conclusion\":\"需求上升\",\"highlights\":[\"Java\"],"
                + "\"sources\":[\"公开招聘平台\"],\"modelVersion\":\"v1\"}";
        JsonNode result = service.predict("Java", "技能维度", "{\"count\":10}");
        assertEquals("需求上升", result.get("conclusion").asText());
        assertTrue(result.get("sources").isArray());
    }

    @Test
    void ac12_predict_rendersStatisticsAndModelVersionIntoPrompt() {
        gateway.generateResponse = "{\"conclusion\":\"需求上升\",\"highlights\":[],\"sources\":[\"公开招聘平台\"]}";
        service.predict("Java", "技能维度", "{\"total\":534}", "DEFAULT_TREND_MODEL/v1");
        assertTrue(gateway.lastPrompt.contains("534"), "预测数值须进入模板，模型不得空口解读");
        assertTrue(gateway.lastPrompt.contains("DEFAULT_TREND_MODEL/v1"), "模型版本须进入模板");
        assertTrue(gateway.lastPrompt.contains("技能维度"));
    }

    @Test
    void ac12_predict_invalidOutput_throws() {
        gateway.generateResponse = "{\"foo\":\"bar\"}";
        assertThrows(Exception.class, () -> service.predict("Java", "技能", "{}"));
    }

    @Test
    void embed_delegatesToGateway() {
        float[] v = service.embed("文本");
        assertArrayEquals(new float[]{1, 0, 0}, v, 0.0001f);
    }

    @Test
    void ac11_semanticSearch_returnsTraceableHits() {
        gateway.embedVector = new float[]{1, 0, 0};
        vectors.upsert(10L, "v1", new float[]{1, 0, 0});
        vectors.upsert(11L, "v1", new float[]{0, 1, 0});
        List<VectorStore.SimilarityHit> hits = service.semanticSearch("v1", "查询文本", 2);
        assertEquals(2, hits.size());
        assertEquals(10L, hits.get(0).getTagId());
    }

    @Test
    void gatewayFailure_explicit_noFabrication() {
        gateway.generateResponse = null; // 模拟网关返回空
        assertThrows(Exception.class, () -> service.extract("岗位", "描述"));
    }
}
