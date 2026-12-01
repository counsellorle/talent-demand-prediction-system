package com.njivt.talent.ai.tag.web;

import com.njivt.talent.ai.tag.SkillTagService;
import com.njivt.talent.ai.tag.domain.SkillTag;
import com.njivt.talent.ai.tag.domain.TagStatus;
import com.njivt.talent.common.log.TraceContext;
import com.njivt.talent.common.response.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * T-027 标签 CRUD 与校正 API（REQ-06 / AC-09/10）。
 * 控制器仅解析请求、调用服务、包装响应，不写业务逻辑。
 */
@RestController
@RequestMapping("/api/v1/tags")
public class SkillTagController {

    private final SkillTagService service;

    public SkillTagController(SkillTagService service) { this.service = service; }

    @GetMapping
    public ApiResponse<List<SkillTag>> list(
            @RequestParam(required = false) String status) {
        if (status == null || status.trim().isEmpty()) {
            return ApiResponse.ok(service.listAll(), TraceContext.get());
        }
        return ApiResponse.ok(service.listByStatus(TagStatus.valueOf(status.toUpperCase())),
                TraceContext.get());
    }

    /** 校正/确认标签：PATCH 局部更新（改名或改状态），不自动归并。 */
    @PatchMapping("/{id}")
    public ApiResponse<SkillTag> patch(@PathVariable Long id, @RequestBody PatchTagRequest req) {
        SkillTag result;
        if (req.getTagName() != null && !req.getTagName().trim().isEmpty()) {
            result = service.updateName(id, req.getTagName(), req.getOperatorId());
        } else if (req.getStatus() != null) {
            result = service.updateStatus(id, TagStatus.valueOf(req.getStatus().toUpperCase()),
                    req.getOperatorId());
        } else {
            result = service.updateStatus(id, TagStatus.CONFIRMED, req.getOperatorId());
        }
        return ApiResponse.ok(result, TraceContext.get());
    }

    /** PATCH 请求体。 */
    public static class PatchTagRequest {
        private String tagName;
        private String status;
        private Long operatorId;

        public String getTagName() { return tagName; }
        public void setTagName(String v) { this.tagName = v; }
        public String getStatus() { return status; }
        public void setStatus(String v) { this.status = v; }
        public Long getOperatorId() { return operatorId; }
        public void setOperatorId(Long v) { this.operatorId = v; }
    }
}
