# 恢复演练流程（C-09 / T-059）

> 目标：验证数据库备份可恢复、恢复后数据完整可核对；向量表（在 MySQL 内，ADR-05）与日志卷纳入备份范围。
> 周期：建议每季度一次；上线前必须完成一次演练并留痕。

## 前置条件

1. 已配置 `deploy/backup/backup.conf`（真实口令，文件权限 600，入 `.gitignore`，不入库）。
2. 目标环境 MySQL 8 可连接；`mysqldump` / `mysql` / `gzip` / `sha256sum` 可用。

## 演练步骤

1. **生成备份**
   ```bash
   bash deploy/backup/backup.sh
   # 产出：talent_db_<时间戳>.sql.gz 与 .sha256
   ```
2. **完整性校验**
   ```bash
   cd deploy/backup/output && sha256sum -c talent_db_<时间戳>.sql.gz.sha256
   ```
3. **恢复到演练库（严禁在生产库直接演练）**
   - 新建独立演练库 `talent_db_drill`；
   - 修改 `backup.conf` 的 `DB_NAME=talent_db_drill`；
   - 执行 `bash deploy/backup/restore.sh <备份文件>`，输入 `YES` 确认。
4. **数据核对清单**
   - [ ] 四类主题库表存在且有数据（`enterprise` / `position` / `demand` / `skill`）；
   - [ ] 溯源三字段 `source_channel` / `collected_at` / `source_ref` 完整（INV-01）；
   - [ ] 向量表 `skill_embedding` 行数与备份前一致（ADR-05 数据在 MySQL 内，随库备份）；
   - [ ] 预测模型至少 1 条 enabled（INV-03）；
   - [ ] 课程体系至少 1 套 ACTIVE（INV-05）、项目案例覆盖 6 环节（AC-19）；
   - [ ] 审计报告表 `audit_log` 可查、记录条数与备份前一致；
   - [ ] V9 安全表 `sys_user` / `sys_role` / `sensitive_review` 就位。
5. **日志卷与 Redis 卷**
   - [ ] `docker compose` 卷 `mysql-data`（含向量）、`redis-data`（刷新令牌）已纳入卷快照策略；
   - [ ] 日志卷挂载路径已纳入备份（见 compose 卷定义）。
6. **留痕**
   - 记录演练时间、备份文件、校验结果、核对人、发现的问题与整改。

## 失败处理

- 校验失败：停止演练，检查备份介质，重新生成备份；
- 恢复后核对不通过：显式记录差异项，不得标注"演练成功"。

> 治理原则：失败显式。任何跳过校验、以空数据冒充达标的行为均不被允许。
