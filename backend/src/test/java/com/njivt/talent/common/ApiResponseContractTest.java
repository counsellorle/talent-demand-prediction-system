package com.njivt.talent.common;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.njivt.talent.common.exception.BusinessException;
import com.njivt.talent.common.exception.ErrorCode;
import com.njivt.talent.common.log.TraceContext;
import com.njivt.talent.common.response.ApiResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * T-005 契约测试：异常响应为规范 JSON，含 traceId，不含堆栈。
 */
class ApiResponseContractTest {
    private final ObjectMapper mapper = new ObjectMapper();

    @AfterEach
    void clean() { TraceContext.clear(); }

    @Test
    void failureResponse_hasCodeMessageTraceId_withoutStacktrace() throws Exception {
        TraceContext.set("trace-abc");
        ApiResponse<Void> resp = ApiResponse.fail(
                ErrorCode.AI_OUTPUT_INVALID.getCode(),
                new BusinessException(ErrorCode.AI_OUTPUT_INVALID).getMessage(),
                TraceContext.get());

        String json = mapper.writeValueAsString(resp);
        assertTrue(json.contains("\"code\":\"E502\""));
        assertTrue(json.contains("\"traceId\":\"trace-abc\""));
        assertTrue(json.contains("\"data\":null"));
        assertFalse(json.contains("StackOverflow"));
        assertFalse(json.contains("at com.njivt"));
    }

    @Test
    void successResponse_hasZeroCode() {
        ApiResponse<String> resp = ApiResponse.ok("hello", "t1");
        assertEquals("0", resp.getCode());
        assertEquals("hello", resp.getData());
        assertEquals("t1", resp.getTraceId());
    }
}
