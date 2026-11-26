package com.njivt.talent.ai.validation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * 大模型输出结构化校验（ADR-03 失败显式原则）。
 * 输出不符合约定结构时抛错，绝不猜测、补全或返回臆造标签。
 */
public class AiResultValidator {

    private final ObjectMapper mapper;

    public AiResultValidator(ObjectMapper mapper) { this.mapper = mapper; }

    /**
     * 校验输出为合法 JSON 且包含所有必需字段。
     *
     * @param raw         大模型原始输出
     * @param requiredFields 必需字段名数组
     * @return 解析后的 JsonNode
     * @throws InvalidAiOutputException 输出非法
     */
    public JsonNode validate(String raw, String... requiredFields) {
        JsonNode node;
        try {
            node = mapper.readTree(raw);
        } catch (Exception e) {
            throw new InvalidAiOutputException("大模型输出非合法 JSON", e);
        }
        if (node == null || !node.isObject()) {
            throw new InvalidAiOutputException("大模型输出非 JSON 对象");
        }
        for (String f : requiredFields) {
            if (!node.has(f) || node.get(f).isNull()) {
                throw new InvalidAiOutputException("大模型输出缺少必需字段: " + f);
            }
        }
        return node;
    }

    public static class InvalidAiOutputException extends RuntimeException {
        public InvalidAiOutputException(String message) { super(message); }
        public InvalidAiOutputException(String message, Throwable cause) { super(message, cause); }
    }
}
