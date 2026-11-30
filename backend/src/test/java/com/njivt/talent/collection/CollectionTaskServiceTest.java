package com.njivt.talent.collection;

import com.njivt.talent.collection.domain.CollectionTask;
import com.njivt.talent.collection.domain.CollectionTaskMode;
import com.njivt.talent.collection.domain.CreateCollectionTaskCommand;
import com.njivt.talent.collection.repository.CollectionTaskRepository;
import com.njivt.talent.collection.repository.InMemoryCollectionTaskRepository;
import com.njivt.talent.collection.service.CollectionTaskService;
import com.njivt.talent.common.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * T-013 采集任务配置 API 测试（先证后码）。
 * AC-03：采集任务可配置并说明来源合法性；INV-09：仅合法公开数据源。
 */
class CollectionTaskServiceTest {

    private CollectionTaskService service;

    @BeforeEach
    void setUp() {
        CollectionTaskRepository repo = new InMemoryCollectionTaskRepository();
        service = new CollectionTaskService(repo);
    }

    private CreateCollectionTaskCommand validCommand() {
        return new CreateCollectionTaskCommand(
                "招聘平台岗位采集",
                1L,
                CollectionTaskMode.MANUAL,
                null,
                "招聘平台公开信息",
                "来源为公开招聘平台，遵循 robots 与网站条款，仅采集公开字段",
                1001L);
    }

    @Test
    void AC_03_采集任务可配置并说明来源合法性() {
        CollectionTask task = service.create(validCommand());
        assertNotNull(task.getId());
        assertEquals("招聘平台岗位采集", task.getTaskName());
        assertEquals(CollectionTaskMode.MANUAL, task.getMode());
        assertNotNull(task.getLegalBasis());
        assertTrue(task.getLegalBasis().contains("公开"));
        assertNotNull(service.getById(task.getId()));
    }

    @Test
    void AC_03_定时模式缺cron表达式被拒绝() {
        CreateCollectionTaskCommand cmd = new CreateCollectionTaskCommand(
                "定时采集", 1L, CollectionTaskMode.SCHEDULED, null,
                "统计公开数据", "公开统计数据", 1001L);
        BusinessException ex = assertThrows(BusinessException.class, () -> service.create(cmd));
        assertEquals("E400", ex.getErrorCode().getCode());
    }

    @Test
    void AC_03_缺数据源合法性说明被拒绝() {
        CreateCollectionTaskCommand cmd = new CreateCollectionTaskCommand(
                "无说明采集", 1L, CollectionTaskMode.MANUAL, null,
                "招聘平台公开信息", "", 1001L);
        assertThrows(BusinessException.class, () -> service.create(cmd));
    }

    @Test
    void INV_09_非公开数据源类型被拒绝() {
        CreateCollectionTaskCommand cmd = new CreateCollectionTaskCommand(
                "非公开采集", 1L, CollectionTaskMode.MANUAL, null,
                "非公开内部渠道", "内部渠道", 1001L);
        BusinessException ex = assertThrows(BusinessException.class, () -> service.create(cmd));
        assertEquals("E412", ex.getErrorCode().getCode());
    }
}
