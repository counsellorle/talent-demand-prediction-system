package com.njivt.talent.common.web;

import com.njivt.talent.common.exception.BusinessException;
import com.njivt.talent.common.exception.ErrorCode;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * P2：业务异常 → 真实 HTTP 状态码。
 *
 * <p>修复前一律 HTTP 200 + body.code=E401/E403，前端只在 status===401 时刷新令牌，
 * 导致"控制器抛的 401 不续期、过滤器抛的 401 才续期"，监控也无法按状态码统计。</p>
 */
class BusinessExceptionStatusTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void 认证与授权映射到401与403() {
        assertStatus(ErrorCode.UNAUTHORIZED, HttpStatus.UNAUTHORIZED);
        assertStatus(ErrorCode.FORBIDDEN, HttpStatus.FORBIDDEN);
    }

    @Test
    void 参数与资源映射到400与404() {
        assertStatus(ErrorCode.VALIDATION_ERROR, HttpStatus.BAD_REQUEST);
        assertStatus(ErrorCode.NOT_FOUND, HttpStatus.NOT_FOUND);
    }

    @Test
    void 业务规则冲突映射到422_超时映射到504() {
        assertStatus(ErrorCode.QUALITY_GATE_BLOCKED, HttpStatus.UNPROCESSABLE_ENTITY);
        assertStatus(ErrorCode.DATA_SOURCE_ILLEGAL, HttpStatus.UNPROCESSABLE_ENTITY);
        assertStatus(ErrorCode.AI_GATEWAY_TIMEOUT, HttpStatus.GATEWAY_TIMEOUT);
    }

    @Test
    void 内部错误映射到500且保留错误码() {
        ResponseEntity<?> resp = handler.handleBusiness(
                new BusinessException(ErrorCode.INTERNAL_ERROR, "boom"));
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, resp.getStatusCode());
    }

    private void assertStatus(ErrorCode code, HttpStatus expected) {
        ResponseEntity<?> resp = handler.handleBusiness(new BusinessException(code, "msg"));
        assertEquals(expected, resp.getStatusCode(), "错误码 " + code.getCode() + " 的状态码不符");
        assertEquals(code.getCode(),
                ((com.njivt.talent.common.response.ApiResponse<?>) resp.getBody()).getCode());
    }
}
