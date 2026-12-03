package com.njivt.talent.collection.web;

import com.njivt.talent.collection.domain.CollectionTask;
import com.njivt.talent.collection.domain.CreateCollectionTaskCommand;
import com.njivt.talent.collection.service.CollectionTaskService;
import com.njivt.talent.common.log.TraceContext;
import com.njivt.talent.common.response.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * T-013 采集任务配置 API（REQ-02 / AC-03）。
 * 控制器仅解析请求、调用服务、包装响应，不写业务逻辑。
 */
@RestController
@RequestMapping("/api/v1/collection/tasks")
public class CollectionTaskController {
    private final CollectionTaskService service;

    public CollectionTaskController(CollectionTaskService service) {
        this.service = service;
    }

    @PostMapping
    public ApiResponse<CollectionTask> create(@RequestBody CreateCollectionTaskRequest req) {
        CreateCollectionTaskCommand cmd = new CreateCollectionTaskCommand(
                req.getTaskName(), req.getSourceId(), req.getMode(), req.getCronExpr(),
                req.getSourceType(), req.getLegalBasis(), req.getSourceConfig(), req.getCreatedBy());
        return ApiResponse.ok(service.create(cmd), TraceContext.get());
    }

    @GetMapping("/{id}")
    public ApiResponse<CollectionTask> getById(@PathVariable Long id) {
        return ApiResponse.ok(service.getById(id), TraceContext.get());
    }

    @GetMapping
    public ApiResponse<List<CollectionTask>> list() {
        return ApiResponse.ok(service.listAll(), TraceContext.get());
    }
}
