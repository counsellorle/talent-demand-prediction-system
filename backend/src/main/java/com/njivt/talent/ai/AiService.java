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
        // 场景取模板名：token 用量可按"哪个提示词模板"归集，便于定位花费来源
        String raw = gateway.generate(prompt, templateName);
        return validator.validate(raw, requiredFields);
    }

    /**
     * 通用调用（数组字段版）：额外校验必需数组非空且元素含指定子字段（T-022/AC-08）。
     */
    public JsonNode generateStructuredArray(String templateName, String version,
                                            Map<String, Object> variables,
                                            String arrayField, String... elementFields) {
        String prompt = prompts.render(templateName, version, variables);
        String raw = gateway.generate(prompt, templateName);
        return validator.validateArrayField(raw, arrayField, elementFields);
    }

    /**
     * T-023 技能抽取（AC-08）：岗位文本 → 结构化技能标签。
     * 返回含 skills 数组（每项含 name/category），失败显式不臆造。
     */
    public JsonNode extract(String position, String description) {
        Map<String, Object> vars = new java.util.HashMap<>();
        vars.put("position", position == null ? "" : position);
        vars.put("description", description == null ? "" : description);
        return generateStructuredArray("skill_extract", null, vars, "skills", "name", "category");
    }

    /**
     * T-024 预测结论（AC-12/14）：维度数据 → 结构化预测结论与解读。
     * conclusion/highlights/sources 必需；数据来源链路可追溯（INV-11）。
     * 模板变量须与 prompts/prediction_conclusion.v1.txt 对齐，否则模型拿不到数值会空口解读。
     */
    public JsonNode predict(String subject, String dimension, String dimensionData) {
        return predict(subject, dimension, dimensionData, null);
    }

    /** 预测结论（带模型版本，供模板 model_version 变量与 limitations 判断）。 */
    public JsonNode predict(String subject, String dimension, String dimensionData, String modelVersion) {
        Map<String, Object> vars = new java.util.HashMap<>();
        vars.put("subject", subject == null ? "" : subject);
        vars.put("dimension", dimension == null ? "" : dimension);
        // 输入数据与统计预测值同源：均为确定性统计算法产出的 JSON（ADR-03 数值不由模型计算）
        vars.put("input_data", dimensionData == null ? "" : dimensionData);
        vars.put("forecast", dimensionData == null ? "" : dimensionData);
        vars.put("demand_rule", "指定时间窗内的公开招聘记录数（确定性统计口径，数值由后端计算）");
        vars.put("model_version", modelVersion == null ? "" : modelVersion);
        return generateStructured("prediction_conclusion", null, vars,
                "conclusion", "highlights", "sources");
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
