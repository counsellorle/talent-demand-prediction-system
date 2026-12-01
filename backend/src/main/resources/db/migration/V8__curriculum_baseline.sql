-- M4 课程与调整域基线数据（AC-17 交付 1 套课程体系 / AC-19 项目案例覆盖全环节）
-- 依据 spec.md T-037/T-038：课程体系为建设期预置交付物（T-037 仅 GET 端点）。
-- 课程与知识库在 spec 术语表标【原文】无溯源要求，按【待确认】不强求溯源三字段。
-- 幂等：WHERE NOT EXISTS 避免重复迁移导致重复数据（与 V6 默认模型一致）。
-- 技能点 tag_id 留空：技能标签须来自真实技能分析结果（AC-18），不以空映射冒充已关联。

-- 1. AI 协同课程体系（INV-05 至少 1 套 ACTIVE）
INSERT INTO course(course_name, course_type, description, status)
SELECT 'AI 协同软件开发', '专业核心课', '面向长三角软件与信息技术服务业的 AI 协同课程体系（基线交付物）', 'ACTIVE'
WHERE NOT EXISTS (SELECT 1 FROM course WHERE course_name = 'AI 协同软件开发' AND status = 'ACTIVE');

-- 2. 知识技能点（AC-18：tag_id 留空，映射状态显式 UNMAPPED，不冒充已关联）
INSERT INTO knowledge_point(point_name, course_id, tag_id, mapping_status)
SELECT '软件需求分析与设计', c.id, NULL, 'UNMAPPED'
FROM course c WHERE c.course_name = 'AI 协同软件开发' AND c.status = 'ACTIVE'
  AND NOT EXISTS (SELECT 1 FROM knowledge_point k WHERE k.point_name = '软件需求分析与设计' AND k.course_id = c.id);

INSERT INTO knowledge_point(point_name, course_id, tag_id, mapping_status)
SELECT 'AI 辅助编码与测试', c.id, NULL, 'UNMAPPED'
FROM course c WHERE c.course_name = 'AI 协同软件开发' AND c.status = 'ACTIVE'
  AND NOT EXISTS (SELECT 1 FROM knowledge_point k WHERE k.point_name = 'AI 辅助编码与测试' AND k.course_id = c.id);

-- 3. 项目案例覆盖软件工程全环节（AC-19：需求/设计/编码/测试/部署/运维）
INSERT INTO project_case(case_name, phase, description, resource_url)
SELECT '需求分析和原型设计案例', '需求', '覆盖需求调研、用户故事与原型设计的项目案例', NULL
WHERE NOT EXISTS (SELECT 1 FROM project_case WHERE case_name = '需求分析和原型设计案例');
INSERT INTO project_case(case_name, phase, description, resource_url)
SELECT '系统架构设计案例', '设计', '覆盖架构设计与数据库设计的项目案例', NULL
WHERE NOT EXISTS (SELECT 1 FROM project_case WHERE case_name = '系统架构设计案例');
INSERT INTO project_case(case_name, phase, description, resource_url)
SELECT '协同编码实现案例', '编码', '覆盖 AI 辅助编码与代码评审的项目案例', NULL
WHERE NOT EXISTS (SELECT 1 FROM project_case WHERE case_name = '协同编码实现案例');
INSERT INTO project_case(case_name, phase, description, resource_url)
SELECT '自动化测试案例', '测试', '覆盖单元测试与集成测试的项目案例', NULL
WHERE NOT EXISTS (SELECT 1 FROM project_case WHERE case_name = '自动化测试案例');
INSERT INTO project_case(case_name, phase, description, resource_url)
SELECT '容器化部署案例', '部署', '覆盖 CI/CD 与容器化部署的项目案例', NULL
WHERE NOT EXISTS (SELECT 1 FROM project_case WHERE case_name = '容器化部署案例');
INSERT INTO project_case(case_name, phase, description, resource_url)
SELECT '系统运维监控案例', '运维', '覆盖日志监控与故障排查的项目案例', NULL
WHERE NOT EXISTS (SELECT 1 FROM project_case WHERE case_name = '系统运维监控案例');
