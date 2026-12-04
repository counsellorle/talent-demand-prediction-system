package com.njivt.talent.collection.service;

/**
 * 采集进度回调（AC-28）。执行器只上报"到哪一步了"，不关心进度存哪里；
 * 由异步任务层把进度写入 async_task，前端轮询展示。
 */
public interface CollectionProgressListener {

    /** 空实现：同步执行时不需要进度。 */
    CollectionProgressListener NOOP = (percent, stage) -> {
    };

    /**
     * @param percent 0~100
     * @param stage   当前阶段说明（抓取中 / 企业入库 / 技能抽取 …）
     */
    void onProgress(int percent, String stage);
}
