package com.njivt.talent.governance;

import java.util.Date;

/**
 * INV-01 来源溯源契约：承载原始/治理数据的业务主题表记录须实现本接口。
 * 三字段缺一即不得入库（T-012 统一校验，失败显式，不静默补默认值）。
 */
public interface TraceableSource {
    String getSourceChannel();
    Date getCollectedAt();
    String getSourceRef();
}
