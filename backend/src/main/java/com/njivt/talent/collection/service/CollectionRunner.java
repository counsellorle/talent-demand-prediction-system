package com.njivt.talent.collection.service;

import com.njivt.talent.collection.domain.CollectionRun;

/**
 * 采集执行入口（M7）。jdbc 模式下真正抓取并入库；memory 模式显式拒绝执行，
 * 避免"配置没开就以为采到了"的静默错误。
 */
public interface CollectionRunner {

    /**
     * 执行一次采集。
     *
     * @param taskId     采集任务 ID
     * @param operatorId 触发人
     * @param predict    入库后是否用真实数据跑一次预测
     */
    CollectionRun run(Long taskId, Long operatorId, boolean predict);
}
