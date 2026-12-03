package com.njivt.talent.collection.service;

import com.njivt.talent.collection.domain.CollectionRun;

/**
 * 内存模式下的采集执行入口：不做任何假入库，直接给出可操作的解决办法。
 */
public class UnavailableCollectionRunner implements CollectionRunner {

    @Override
    public CollectionRun run(Long taskId, Long operatorId, boolean predict) {
        throw new com.njivt.talent.common.exception.BusinessException(
                com.njivt.talent.common.exception.ErrorCode.VALIDATION_ERROR,
                "当前为内存模式（APP_PERSISTENCE=memory），采集执行需要落库，请以 APP_PERSISTENCE=jdbc 启动后端");
    }
}
