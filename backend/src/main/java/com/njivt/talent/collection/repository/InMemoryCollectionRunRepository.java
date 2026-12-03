package com.njivt.talent.collection.repository;

import com.njivt.talent.collection.domain.CollectionRun;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 内存版采集执行记录仓储（测试/无库环境；生产使用 JdbcCollectionRunRepository）。 */
public class InMemoryCollectionRunRepository implements CollectionRunRepository {

    private final Map<Long, CollectionRun> store = new LinkedHashMap<Long, CollectionRun>();
    private long seq = 0;

    @Override
    public synchronized CollectionRun save(CollectionRun run) {
        if (run.getId() == null) {
            run.setId(++seq);
        }
        store.put(run.getId(), run);
        return run;
    }

    @Override
    public CollectionRun findById(Long id) {
        return id == null ? null : store.get(id);
    }

    @Override
    public List<CollectionRun> findRecent(Long taskId, int limit) {
        List<CollectionRun> out = new ArrayList<CollectionRun>();
        List<CollectionRun> all = new ArrayList<CollectionRun>(store.values());
        for (int i = all.size() - 1; i >= 0 && out.size() < (limit <= 0 ? 20 : limit); i--) {
            CollectionRun run = all.get(i);
            if (taskId == null || taskId.equals(run.getTaskId())) {
                out.add(run);
            }
        }
        return out;
    }
}
