package com.njivt.talent.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.njivt.talent.ai.gateway.LlmGateway;
import com.njivt.talent.ai.prompts.PromptRepository;
import com.njivt.talent.ai.validation.AiResultValidator;
import com.njivt.talent.ai.vector.VectorStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * AI 适配层门面（ADR-02：并入后端 ai 模块）。
 * 业务域通过本服务调用大模型能力，不感知网关、Prompt、向量实现细节。
 * M0 骨架：打通"取模板→渲染→调网关→结构化校验"主链路；抽取/预测业务方法在 M2 落地。
 */
@Service
public class AiService {

    private static final Logger log = LoggerFactory.getLogger(AiService.class);

    private final LlmGateway gateway;
    private final PromptRepository prompts;
    private final AiResultValidator validator;
    private final VectorStore vectorStore;

    public AiService(LlmGateway gateway, PromptRepository prompts,
                     AiResultValidator validator, VectorStore vectorStore) {
        this.gateway = gateway;
        this.prompts = prompts;
        this.validator = validator;
        this.vectorStore = vectorStore;
    }

    /**
     * 通用调用：取模板 → 渲染 → 调大模型 → 结构化校验。
     * 失败显式：任一步异常均向上抛，不返回臆造结果。
     *
     * @param templateName 模板名
     * @param version      模板版本（null 取当前）
     * @param variables    模板变量
     * @param requiredFields 输出必需字段
     * @return 校验后的 JSON
     */
    public JsonNode generateStructured(String templateName, String version,
                                       Map<String, Object> variables, String... requiredFields) {
        String prompt = prompts.render(templateName, version, variables);
        String raw = gateway.generate(prompt);
        return validator.validate(raw, requiredFields);
    }

    /** 向量化（供 M2 标签入库与语义检索调用）。 */
    public float[] embed(String text) {
        return gateway.embed(text);
    }

    /** 语义检索（供 M2 关联分析调用）。 */
    public List<VectorStore.SimilarityHit> semanticSearch(String modelVersion, String text, int topK) {
        float[] q = gateway.embed(text);
        return vectorStore.search(modelVersion, q, topK);
    }
}
