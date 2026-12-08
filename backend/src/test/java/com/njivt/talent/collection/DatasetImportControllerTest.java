package com.njivt.talent.collection;

import com.njivt.talent.audit.AuditService;
import com.njivt.talent.collection.service.DatasetImportService;
import com.njivt.talent.collection.web.DatasetImportController;
import com.njivt.talent.common.exception.BusinessException;
import com.njivt.talent.common.exception.ErrorCode;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * P2：上传导入的错误语义。
 *
 * <p>修复前 `@RequestParam("file")` 是必填项，缺文件时 Spring 抛 Multipart 异常，
 * 又被全局处理器并入"文件超限"分支，返回 413「文件超过上传上限」——
 * 客户端传错字段名也会被告知"文件太大"，无法自查。现在缺文件显式 E400。</p>
 */
class DatasetImportControllerTest {

    @Test
    void 缺少文件返回E400而不是413() {
        DatasetImportService service = mock(DatasetImportService.class);
        DatasetImportController controller = new DatasetImportController(service, new AuditService());

        BusinessException ex = assertThrows(BusinessException.class,
                () -> controller.upload(null, new MockHttpServletRequest()));

        assertEquals(ErrorCode.VALIDATION_ERROR, ex.getErrorCode());
        assertEquals("E400", ex.getErrorCode().getCode());
        verifyNoInteractions(service); // 参数不合法时不应触达服务层
    }
}
