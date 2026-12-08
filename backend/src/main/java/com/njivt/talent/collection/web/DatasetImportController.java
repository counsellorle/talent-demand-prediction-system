package com.njivt.talent.collection.web;

import com.njivt.talent.audit.AuditService;
import com.njivt.talent.auth.JwtAuthFilter;
import com.njivt.talent.collection.service.DatasetImportService;
import com.njivt.talent.common.exception.BusinessException;
import com.njivt.talent.common.exception.ErrorCode;
import com.njivt.talent.common.log.TraceContext;
import com.njivt.talent.common.response.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

/**
 * 数据集上传导入 API（M9）。
 *
 * <ul>
 *   <li>GET  /api/v1/collection/import/limits  上传限制（大小/行数/格式），前端据此提前拦截</li>
 *   <li>POST /api/v1/collection/import         上传 CSV/XLSX 并导入（超限显式拒绝）</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/v1/collection/import")
public class DatasetImportController {

    private final DatasetImportService service;
    private final AuditService audit;

    public DatasetImportController(DatasetImportService service, AuditService audit) {
        this.service = service;
        this.audit = audit;
    }

    @GetMapping("/limits")
    public ApiResponse<Map<String, Object>> limits() {
        return ApiResponse.ok(service.limits(), TraceContext.get());
    }

    @PostMapping
    public ApiResponse<Map<String, Object>> upload(
            @RequestParam(value = "file", required = false) MultipartFile file,
            javax.servlet.http.HttpServletRequest request) {
        // 缺少文件是客户端参数问题（E400），不能落到"文件超限（413）"的兜底分支上
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                    "缺少上传文件：表单字段名应为 file，且不能为空文件");
        }
        Object subject = request.getAttribute(JwtAuthFilter.SUBJECT_ATTRIBUTE);
        String actor = subject instanceof String ? (String) subject : null;
        // 操作人只取令牌主体：客户端传的 operatorId 一律不采信（可伪造）。
        // 任务表 createdBy 是数字列，账号制上传统一记 0；真实操作人进审计日志与任务合法依据
        Map<String, Object> result = service.importFile(file, 0L, actor);
        audit.record(actor, "DATASET_IMPORT",
                "上传导入 " + result.get("fileName") + " 行数=" + result.get("rows")
                        + " 任务=" + result.get("collectionTaskId"), "success");
        return ApiResponse.ok(result, TraceContext.get());
    }
}
