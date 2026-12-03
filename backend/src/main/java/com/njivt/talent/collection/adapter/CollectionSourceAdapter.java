package com.njivt.talent.collection.adapter;

/**
 * 数据源适配器（M7）：把某一类来源统一为 FetchResult。
 * 新增来源只需实现本接口并在装配中注册，入库服务与页面不变（对扩展开放）。
 */
public interface CollectionSourceAdapter {

    /** 适配器标识，与 collection_task.source_config.adapter 对应。 */
    String adapter();

    /**
     * 抓取/读取数据。
     *
     * @throws IllegalArgumentException 配置不合法（文件不存在、URL 不在白名单等，属调用方错误）
     * @throws IllegalStateException    数据源不可达或返回结构不可解析（失败显式，不静默返回空）
     */
    FetchResult fetch(CollectionSourceConfig config) throws Exception;
}
