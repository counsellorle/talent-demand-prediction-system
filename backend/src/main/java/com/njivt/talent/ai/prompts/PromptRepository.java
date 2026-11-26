package com.njivt.talent.ai.prompts;

import java.util.Map;

/**
 * Prompt 模板仓储（ADR-03：模板是关键资产，须版本化、可评审、可回滚）。
 * M0 骨架：接口先行；M2 落地为数据库/配置中心存储与版本管理。
 */
public interface PromptRepository {

    /**
     * 取指定名称与版本的模板。
     *
     * @param name    模板名（如 skill_extract / trend_interpret）
     * @param version 版本号；null 表示取当前激活版本
     * @return 模板文本
     * @throws PromptNotFoundException 模板不存在
     */
    String get(String name, String version);

    /** 按变量渲染模板。 */
    String render(String name, String version, Map<String, Object> variables);

    class PromptNotFoundException extends RuntimeException {
        public PromptNotFoundException(String message) { super(message); }
        public PromptNotFoundException(String message, Throwable cause) { super(message, cause); }
    }
}
