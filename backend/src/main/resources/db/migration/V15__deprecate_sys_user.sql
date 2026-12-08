-- P2：标注 sys_user 为废弃表
-- 背景：V9 建了 sys_user，但 M9 引入账号维护后，登录与账号增删改全部走 sys_account
--       （JdbcUserDirectory / AccountAdmin）。sys_user 已无任何代码写入路径，
--       仅被 V3/V7/V10 的注释当作 "created_by / proposer_id 的外键语义" 引用。
-- 处理：不删表（历史数据与注释语义仍在），只在库内显式标注废弃，避免后来者误用。
-- 若后续确认业务不再引用，可另起迁移删表并把数字列改为操作人账号字符串。

ALTER TABLE sys_user
    COMMENT = 'DEPRECATED（M9+）：登录与账号维护走 sys_account，本表仅保留历史引用，禁止再写入';

ALTER TABLE sys_user
    MODIFY COLUMN password_hash VARCHAR(128)
        COMMENT 'DEPRECATED：历史口令摘要，现行账号请查 sys_account.password_hash';
