package com.njivt.talent.common;

import com.njivt.talent.common.config.AppProperties;
import org.junit.jupiter.api.Test;

import javax.validation.ConstraintViolation;
import javax.validation.Validation;
import javax.validation.Validator;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * T-004 验证：@Validated 必填项缺失时产生约束违反（Spring 启动绑定阶段会据此快速失败）。
 */
class ConfigValidationTest {
    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    private static AppProperties props(String secret) {
        AppProperties p = new AppProperties();
        p.getJwt().setSecret(secret);
        p.getJwt().setAccessTokenTtlHours(2);
        p.getJwt().setRefreshTokenTtlDays(7);
        p.getAiService().setLlmGatewayUrl("http://localhost:9999/v1");
        p.getAiService().setApiKey("test-key");
        p.getTrace().setHeaderName("X-Trace-Id");
        return p;
    }

    @Test
    void missingJwtSecret_producesConstraintViolation() {
        Set<ConstraintViolation<AppProperties>> violations = validator.validate(props(null));
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().endsWith("secret")));
    }

    @Test
    void completeConfig_hasNoViolations() {
        assertTrue(validator.validate(props("test-secret")).isEmpty());
    }
}
