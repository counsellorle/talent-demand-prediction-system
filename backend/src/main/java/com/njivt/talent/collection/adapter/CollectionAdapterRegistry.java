package com.njivt.talent.collection.adapter;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 适配器注册表（M7）：按 adapter 标识查找实现，未注册时显式报错并列出可用项。
 */
public class CollectionAdapterRegistry {

    private final Map<String, CollectionSourceAdapter> adapters =
            new LinkedHashMap<String, CollectionSourceAdapter>();

    public CollectionAdapterRegistry(List<CollectionSourceAdapter> list) {
        if (list != null) {
            for (CollectionSourceAdapter adapter : list) {
                adapters.put(adapter.adapter().toUpperCase(), adapter);
            }
        }
    }

    public CollectionSourceAdapter require(String adapter) {
        String key = adapter == null ? "" : adapter.trim().toUpperCase();
        CollectionSourceAdapter found = adapters.get(key);
        if (found == null) {
            throw new IllegalArgumentException("不支持的数据源适配器: " + adapter
                    + "，可用: " + new ArrayList<String>(adapters.keySet()));
        }
        return found;
    }

    public List<String> names() {
        return new ArrayList<String>(adapters.keySet());
    }
}
