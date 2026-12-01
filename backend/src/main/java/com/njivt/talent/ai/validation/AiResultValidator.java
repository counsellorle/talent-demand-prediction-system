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

    /**
     * 校验必需字段为非空数组，且每个元素都含指定子字段（T-022 / AC-08）。
     * 不补全、不猜测：空数组、类型错误、元素缺字段一律抛错。
     *
     * @param raw           大模型原始输出
     * @param arrayField    必需数组字段名
     * @param elementFields 每个数组元素必须包含的子字段
     */
    public JsonNode validateArrayField(String raw, String arrayField, String... elementFields) {
        JsonNode node = validate(raw, arrayField);
        JsonNode arr = node.get(arrayField);
        if (!arr.isArray()) {
            throw new InvalidAiOutputException("字段 " + arrayField + " 必须是数组");
        }
        if (arr.size() == 0) {
            throw new InvalidAiOutputException("字段 " + arrayField + " 不能为空数组");
        }
        for (int i = 0; i < arr.size(); i++) {
            JsonNode el = arr.get(i);
            if (el == null || !el.isObject()) {
                throw new InvalidAiOutputException("字段 " + arrayField + " 第 " + (i + 1) + " 个元素非对象");
            }
            for (String f : elementFields) {
                if (!el.has(f) || el.get(f).isNull()) {
                    throw new InvalidAiOutputException(
                            "字段 " + arrayField + " 第 " + (i + 1) + " 个元素缺少子字段: " + f);
                }
            }
        }
        return node;
    }

    public static class InvalidAiOutputException extends RuntimeException {
        public InvalidAiOutputException(String message) { super(message); }
        public InvalidAiOutputException(String message, Throwable cause) { super(message, cause); }
    }
}
