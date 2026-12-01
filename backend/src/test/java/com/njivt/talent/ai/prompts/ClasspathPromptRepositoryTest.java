package com.njivt.talent.ai.prompts;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 集成回归：模板按 *.vN.txt 命名，业务门面以 version=null 表示"取当前版本"。
 * null 时必须解析到 v1 模板，否则 M3 预测编排在运行期报"模板不存在"。
 */
class ClasspathPromptRepositoryTest {

    private final ClasspathPromptRepository repo = new ClasspathPromptRepository();

    @Test
    void nullVersion_resolvesToCurrentV1Template() {
        String tpl = repo.get("prediction_conclusion", null);
        assertNotNull(tpl);
        assertTrue(tpl.contains("conclusion"), "应解析到 prediction_conclusion.v1.txt");
    }

    @Test
    void explicitVersion_stillWorks() {
        String tpl = repo.get("skill_extract", "1");
        assertNotNull(tpl);
        assertTrue(tpl.contains("skills"));
    }

    @Test
    void renderNullVersion_replacesVariables() {
        Map<String, Object> vars = new HashMap<String, Object>();
        vars.put("dimension", "SKILL");
        vars.put("input_data", "{}");
        vars.put("forecast", "{}");
        vars.put("demand_rule", "默认口径");
        vars.put("model_version", "v1");
        String rendered = repo.render("prediction_conclusion", null, vars);
        assertTrue(rendered.contains("默认口径"), "变量须被渲染");
        assertFalse(rendered.contains("${"), "不得残留未替换变量");
    }
}
