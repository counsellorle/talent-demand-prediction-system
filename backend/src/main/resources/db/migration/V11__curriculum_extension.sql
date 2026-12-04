-- M7+ 课程体系扩充与知识点映射留痕（REQ-12/13，AC-17/18）
-- 背景：V8 只预置 1 门课 + 2 个知识点（满足"至少 1 套"的最低口径），页面上看就是"只有一个课程"。
-- 本次按专业课程体系口径补齐：8 门课 / 23 个知识点，知识点名称与采集到的真实技能标签对齐。
-- 幂等：全部 INSERT ... SELECT ... WHERE NOT EXISTS，重复执行不产生重复数据。
-- 映射状态仍由应用层（KnowledgePointMappingService）依据真实 skill_tag 回填，迁移里不写 MAPPED。

-- 1. 知识点映射留痕列（记录匹配到哪个技能标签、依据是什么；未匹配时写明原因）
ALTER TABLE knowledge_point
    ADD COLUMN mapping_note VARCHAR(512) NULL COMMENT '映射依据/未映射原因（AC-18 可解释）' AFTER mapping_status;

-- 2. 课程体系扩充（保留 V8 的"AI 协同软件开发"，补齐专业基础/核心/拓展课）
INSERT INTO course(course_name, course_type, description, status)
SELECT '程序设计基础（Java）', '专业基础课', 'Java 语法、面向对象与集合并发，专业能力底座', 'ACTIVE'
WHERE NOT EXISTS (SELECT 1 FROM course WHERE course_name = '程序设计基础（Java）');

INSERT INTO course(course_name, course_type, description, status)
SELECT 'Web 前端开发技术', '专业核心课', 'Vue 组件化、交互编程与前后端分离联调', 'ACTIVE'
WHERE NOT EXISTS (SELECT 1 FROM course WHERE course_name = 'Web 前端开发技术');

INSERT INTO course(course_name, course_type, description, status)
SELECT '数据库技术应用', '专业核心课', 'SQL 优化、MySQL 事务索引与缓存中间件', 'ACTIVE'
WHERE NOT EXISTS (SELECT 1 FROM course WHERE course_name = '数据库技术应用');

INSERT INTO course(course_name, course_type, description, status)
SELECT '微服务与云原生架构', '专业核心课', 'Spring Boot 微服务、容器化与 Kubernetes 编排', 'ACTIVE'
WHERE NOT EXISTS (SELECT 1 FROM course WHERE course_name = '微服务与云原生架构');

INSERT INTO course(course_name, course_type, description, status)
SELECT '软件测试与质量保障', '专业核心课', '自动化测试、持续集成与性能安全测试', 'ACTIVE'
WHERE NOT EXISTS (SELECT 1 FROM course WHERE course_name = '软件测试与质量保障');

INSERT INTO course(course_name, course_type, description, status)
SELECT '数据分析与机器学习应用', '专业拓展课', '数据分析、机器学习建模与大数据处理', 'ACTIVE'
WHERE NOT EXISTS (SELECT 1 FROM course WHERE course_name = '数据分析与机器学习应用');

INSERT INTO course(course_name, course_type, description, status)
SELECT '需求分析与产品设计', '专业基础课', '需求调研、原型交互与产品协作', 'ACTIVE'
WHERE NOT EXISTS (SELECT 1 FROM course WHERE course_name = '需求分析与产品设计');

-- 3. 知识点（每门课 3 个，名称与采集词表中的技能标签一一对应，便于按真实数据回填映射）
-- 3.1 程序设计基础（Java）
INSERT INTO knowledge_point(point_name, course_id, tag_id, mapping_status)
SELECT 'Java 语言基础', c.id, NULL, 'UNMAPPED' FROM course c
WHERE c.course_name = '程序设计基础（Java）'
  AND NOT EXISTS (SELECT 1 FROM knowledge_point k WHERE k.point_name = 'Java 语言基础' AND k.course_id = c.id);
INSERT INTO knowledge_point(point_name, course_id, tag_id, mapping_status)
SELECT 'Python 数据处理', c.id, NULL, 'UNMAPPED' FROM course c
WHERE c.course_name = '程序设计基础（Java）'
  AND NOT EXISTS (SELECT 1 FROM knowledge_point k WHERE k.point_name = 'Python 数据处理' AND k.course_id = c.id);
INSERT INTO knowledge_point(point_name, course_id, tag_id, mapping_status)
SELECT '算法与数据结构', c.id, NULL, 'UNMAPPED' FROM course c
WHERE c.course_name = '程序设计基础（Java）'
  AND NOT EXISTS (SELECT 1 FROM knowledge_point k WHERE k.point_name = '算法与数据结构' AND k.course_id = c.id);

-- 3.2 Web 前端开发技术
INSERT INTO knowledge_point(point_name, course_id, tag_id, mapping_status)
SELECT 'Vue 组件化开发', c.id, NULL, 'UNMAPPED' FROM course c
WHERE c.course_name = 'Web 前端开发技术'
  AND NOT EXISTS (SELECT 1 FROM knowledge_point k WHERE k.point_name = 'Vue 组件化开发' AND k.course_id = c.id);
INSERT INTO knowledge_point(point_name, course_id, tag_id, mapping_status)
SELECT '前端交互编程', c.id, NULL, 'UNMAPPED' FROM course c
WHERE c.course_name = 'Web 前端开发技术'
  AND NOT EXISTS (SELECT 1 FROM knowledge_point k WHERE k.point_name = '前端交互编程' AND k.course_id = c.id);
INSERT INTO knowledge_point(point_name, course_id, tag_id, mapping_status)
SELECT '前后端分离与接口联调', c.id, NULL, 'UNMAPPED' FROM course c
WHERE c.course_name = 'Web 前端开发技术'
  AND NOT EXISTS (SELECT 1 FROM knowledge_point k WHERE k.point_name = '前后端分离与接口联调' AND k.course_id = c.id);

-- 3.3 数据库技术应用
INSERT INTO knowledge_point(point_name, course_id, tag_id, mapping_status)
SELECT 'SQL 查询与优化', c.id, NULL, 'UNMAPPED' FROM course c
WHERE c.course_name = '数据库技术应用'
  AND NOT EXISTS (SELECT 1 FROM knowledge_point k WHERE k.point_name = 'SQL 查询与优化' AND k.course_id = c.id);
INSERT INTO knowledge_point(point_name, course_id, tag_id, mapping_status)
SELECT 'MySQL 索引与事务', c.id, NULL, 'UNMAPPED' FROM course c
WHERE c.course_name = '数据库技术应用'
  AND NOT EXISTS (SELECT 1 FROM knowledge_point k WHERE k.point_name = 'MySQL 索引与事务' AND k.course_id = c.id);
INSERT INTO knowledge_point(point_name, course_id, tag_id, mapping_status)
SELECT '缓存与消息中间件', c.id, NULL, 'UNMAPPED' FROM course c
WHERE c.course_name = '数据库技术应用'
  AND NOT EXISTS (SELECT 1 FROM knowledge_point k WHERE k.point_name = '缓存与消息中间件' AND k.course_id = c.id);

-- 3.4 微服务与云原生架构
INSERT INTO knowledge_point(point_name, course_id, tag_id, mapping_status)
SELECT 'Spring Boot 微服务开发', c.id, NULL, 'UNMAPPED' FROM course c
WHERE c.course_name = '微服务与云原生架构'
  AND NOT EXISTS (SELECT 1 FROM knowledge_point k WHERE k.point_name = 'Spring Boot 微服务开发' AND k.course_id = c.id);
INSERT INTO knowledge_point(point_name, course_id, tag_id, mapping_status)
SELECT '容器化部署', c.id, NULL, 'UNMAPPED' FROM course c
WHERE c.course_name = '微服务与云原生架构'
  AND NOT EXISTS (SELECT 1 FROM knowledge_point k WHERE k.point_name = '容器化部署' AND k.course_id = c.id);
INSERT INTO knowledge_point(point_name, course_id, tag_id, mapping_status)
SELECT 'Kubernetes 编排与运维', c.id, NULL, 'UNMAPPED' FROM course c
WHERE c.course_name = '微服务与云原生架构'
  AND NOT EXISTS (SELECT 1 FROM knowledge_point k WHERE k.point_name = 'Kubernetes 编排与运维' AND k.course_id = c.id);

-- 3.5 软件测试与质量保障
INSERT INTO knowledge_point(point_name, course_id, tag_id, mapping_status)
SELECT '自动化测试', c.id, NULL, 'UNMAPPED' FROM course c
WHERE c.course_name = '软件测试与质量保障'
  AND NOT EXISTS (SELECT 1 FROM knowledge_point k WHERE k.point_name = '自动化测试' AND k.course_id = c.id);
INSERT INTO knowledge_point(point_name, course_id, tag_id, mapping_status)
SELECT '持续集成与交付', c.id, NULL, 'UNMAPPED' FROM course c
WHERE c.course_name = '软件测试与质量保障'
  AND NOT EXISTS (SELECT 1 FROM knowledge_point k WHERE k.point_name = '持续集成与交付' AND k.course_id = c.id);
INSERT INTO knowledge_point(point_name, course_id, tag_id, mapping_status)
SELECT '性能与安全测试', c.id, NULL, 'UNMAPPED' FROM course c
WHERE c.course_name = '软件测试与质量保障'
  AND NOT EXISTS (SELECT 1 FROM knowledge_point k WHERE k.point_name = '性能与安全测试' AND k.course_id = c.id);

-- 3.6 数据分析与机器学习应用
INSERT INTO knowledge_point(point_name, course_id, tag_id, mapping_status)
SELECT '数据分析与可视化', c.id, NULL, 'UNMAPPED' FROM course c
WHERE c.course_name = '数据分析与机器学习应用'
  AND NOT EXISTS (SELECT 1 FROM knowledge_point k WHERE k.point_name = '数据分析与可视化' AND k.course_id = c.id);
INSERT INTO knowledge_point(point_name, course_id, tag_id, mapping_status)
SELECT '机器学习建模', c.id, NULL, 'UNMAPPED' FROM course c
WHERE c.course_name = '数据分析与机器学习应用'
  AND NOT EXISTS (SELECT 1 FROM knowledge_point k WHERE k.point_name = '机器学习建模' AND k.course_id = c.id);
INSERT INTO knowledge_point(point_name, course_id, tag_id, mapping_status)
SELECT '大数据处理', c.id, NULL, 'UNMAPPED' FROM course c
WHERE c.course_name = '数据分析与机器学习应用'
  AND NOT EXISTS (SELECT 1 FROM knowledge_point k WHERE k.point_name = '大数据处理' AND k.course_id = c.id);

-- 3.7 需求分析与产品设计
INSERT INTO knowledge_point(point_name, course_id, tag_id, mapping_status)
SELECT '需求调研与用户故事', c.id, NULL, 'UNMAPPED' FROM course c
WHERE c.course_name = '需求分析与产品设计'
  AND NOT EXISTS (SELECT 1 FROM knowledge_point k WHERE k.point_name = '需求调研与用户故事' AND k.course_id = c.id);
INSERT INTO knowledge_point(point_name, course_id, tag_id, mapping_status)
SELECT '原型与交互设计', c.id, NULL, 'UNMAPPED' FROM course c
WHERE c.course_name = '需求分析与产品设计'
  AND NOT EXISTS (SELECT 1 FROM knowledge_point k WHERE k.point_name = '原型与交互设计' AND k.course_id = c.id);
INSERT INTO knowledge_point(point_name, course_id, tag_id, mapping_status)
SELECT '项目协作与版本管理', c.id, NULL, 'UNMAPPED' FROM course c
WHERE c.course_name = '需求分析与产品设计'
  AND NOT EXISTS (SELECT 1 FROM knowledge_point k WHERE k.point_name = '项目协作与版本管理' AND k.course_id = c.id);

-- 3.8 AI 协同软件开发（补齐第 3 个点，原有 2 个点保留）
INSERT INTO knowledge_point(point_name, course_id, tag_id, mapping_status)
SELECT 'AI 协同研发流程', c.id, NULL, 'UNMAPPED' FROM course c
WHERE c.course_name = 'AI 协同软件开发'
  AND NOT EXISTS (SELECT 1 FROM knowledge_point k WHERE k.point_name = 'AI 协同研发流程' AND k.course_id = c.id);
