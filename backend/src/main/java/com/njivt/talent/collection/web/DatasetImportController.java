package com.njivt.talent.collection.web;

import com.njivt.talent.audit.AuditService;
import com.njivt.talent.auth.JwtAuthFilter;
import com.njivt.talent.collection.service.DatasetImportService;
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
    public ApiResponse<Map<String, Object>> upload(@RequestParam("file") MultipartFile file,
                                                   @RequestParam(name = "operatorId", required = false) Long operatorId,
                                                   javax.servlet.http.HttpServletRequest request) {
        Long user = operatorId;
        if (user == null) {
            Object fromToken = request.getAttribute("userId");
            if (fromToken instanceof Number) user = ((Number) fromToken).longValue();
        }
        Object subject = request.getAttribute(JwtAuthFilter.SUBJECT_ATTRIBUTE);
        String actor = subject instanceof String ? (String) subject : null;
        // 任务表 createdBy 是数字列，账号制上传统一记 0；真实操作人进审计日志与任务合法依据
        Map<String, Object> result = service.importFile(file, user == null ? 0L : user, actor);
        audit.record(actor, "DATASET_IMPORT",
                "上传导入 " + result.get("fileName") + " 行数=" + result.get("rows")
                        + " 任务=" + result.get("collectionTaskId"), "success");
        return ApiResponse.ok(result, TraceContext.get());
    }
}
