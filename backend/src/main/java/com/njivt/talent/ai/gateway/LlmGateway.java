package com.njivt.talent.ai.gateway;

import com.njivt.talent.ai.settings.AiRuntimeConfig;

/**
 * 大模型网关抽象（ADR-03 纯大模型网关）。
 * 统一屏蔽国产/主流模型差异；业务只依赖此接口，不感知具体模型厂商。
 */
public interface LlmGateway {

    /**
     * 文本生成：按 Prompt 模板渲染后的消息调用大模型。
     *
     * @param prompt 完整提示词
     * @return 模型原始文本输出（未经结构化校验）
     * @throws AiGatewayException 网关不可达、超时或非 2xx
     */
    String generate(String prompt);

    /**
     * 文本生成并标注业务场景（M9）：场景用于把 token 用量归类到
     * 预测 / 报告 / 测试等来源，便于回答"token 花在哪"。
     * 默认实现退化为 {@link #generate(String)}，兼容既有测试替身。
     */
    default String generate(String prompt, String scene) {
        return generate(prompt);
    }

    /**
     * 用指定配置生成（M9）：连通性测试需要在"设为默认"之前先试一次，
     * 因此允许显式传入一套运行时配置。
     */
    default String generate(String prompt, AiRuntimeConfig cfg, String scene) {
        return generate(prompt, scene);
    }

    /**
     * 文本向量化：调用网关 embedding 接口。
     *
     * @param text 待向量化文本
     * @return 浮点向量（维度由模型决定）
     * @throws AiGatewayException 网关不可达、超时或非 2xx
     */
    float[] embed(String text);

    /** 网关调用失败（超时/不可达/非法响应），失败显式原则：不得静默返回空结果。 */
    class AiGatewayException extends RuntimeException {
        public AiGatewayException(String message) { super(message); }
        public AiGatewayException(String message, Throwable cause) { super(message, cause); }
    }
}
