package com.njivt.talent.prediction.domain;

/**
 * 异步任务状态（ADR-07/08，AC-28/29）。
 */
public enum TaskStatus {
    PENDING, RUNNING, DONE, FAILED, DEAD_LETTER
}
