package com.njivt.talent.ai.validation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * T-022 验证：结构化输出校验器（AC-08 抽取 / AC-12 预测）。
 * 失败显式：非法结构、空数组、元素缺字段均抛错，不猜测、不补全。
 */
class AiResultValidatorTest {

    private AiResultValidator validator;

    @BeforeEach
    void setup() {
        validator = new AiResultValidator(new ObjectMapper());
    }

    @Test
    void ac08_validExtraction_passes() {
        String raw = "{\"skills\":[{\"name\":\"Java\",\"category\":\"SKILL\"},"
                + "{\"name\":\"Spring Boot\",\"category\":\"TOOL\"}]}";
        JsonNode node = validator.validateArrayField(raw, "skills", "name", "category");
        assertEquals(2, node.get("skills").size());
    }

    @Test
    void ac12_validPrediction_passes() {
        String raw = "{\"conclusion\":\"需求上升\",\"highlights\":[\"Java\"],"
                + "\"sources\":[\"公开招聘平台\"],\"modelVersion\":\"v1\"}";
        JsonNode node = validator.validate(raw, "conclusion", "highlights", "sources");
        assertTrue(node.get("highlights").isArray());
    }

    @Test
    void invalidJson_throws_noGuess() {
        assertThrows(AiResultValidator.InvalidAiOutputException.class,
                () -> validator.validate("这不是JSON", "skills"));
    }

    @Test
    void missingRequiredField_throws_noComplete() {
        assertThrows(AiResultValidator.InvalidAiOutputException.class,
                () -> validator.validate("{\"skills\":[]}", "conclusion"));
    }

    @Test
    void emptyRequiredArray_throws() {
        assertThrows(AiResultValidator.InvalidAiOutputException.class,
                () -> validator.validateArrayField("{\"skills\":[]}", "skills", "name"));
    }

    @Test
    void arrayElementMissingSubField_throws() {
        String raw = "{\"skills\":[{\"name\":\"Java\"}]}";
        assertThrows(AiResultValidator.InvalidAiOutputException.class,
                () -> validator.validateArrayField(raw, "skills", "name", "category"));
    }

    @Test
    void arrayFieldWrongType_throws() {
        assertThrows(AiResultValidator.InvalidAiOutputException.class,
                () -> validator.validateArrayField("{\"skills\":\"Java\"}", "skills", "name"));
    }
}
