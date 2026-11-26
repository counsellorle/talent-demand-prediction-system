高校产业数据库与人才需求预测系统 —— AI 业务场景提示词库
================================================================

用途
----
本目录存放系统各业务场景的大模型提示词模板，随项目代码一并提交到 GitHub。
架构依据：plan.md ADR-02 / ADR-03（AI 适配层并入后端 ai 模块，纯大模型网关，不写本地模型算法）。
业务依据：spec.md 第 7 章 SCN-01~SCN-08、REQ-05~REQ-16 及业务口径约定。

模板规范
--------
1. 命名：{场景名}.v{版本号}.txt，例如 skill_extract.v1.txt。
2. 变量：使用 ${变量名} 占位符，由后端 ClasspathPromptRepository.render 渲染；未提供值的变量会被渲染为空串。
3. 输出：所有模板要求大模型只输出 JSON 对象，由 AiResultValidator 做结构化校验；校验失败显式抛错，不猜测、不补全。
4. 口径：热度、人才需求、预警等业务口径以 spec.md 第 3 章约定为准，调用方通过变量传入实际口径，调整须留痕。
5. 变更：模板须版本化，升级时新建 vN 文件，不覆盖旧版本；切换大模型后须重新评测（REQ-11）。

模板清单
--------
skill_extract.v1.txt          技能抽取            SCN-03 / REQ-05    AiService.extract
skill_tag_normalize.v1.txt    标签规范化校正      SCN-03 / REQ-06    标签校正流程
trend_interpretation.v1.txt   趋势解读            SCN-02/04 / REQ-03/07   趋势分析
correlation_analysis.v1.txt   技能关联分析        SCN-04 / REQ-07    关联分析
prediction_conclusion.v1.txt  预测结论解读        SCN-05 / REQ-08/09  AiService.predict
warning_judgment.v1.txt       预警等级判断        SCN-05 / REQ-10    预警输出
model_evaluation.v1.txt       模型评估解读        SCN-05 / REQ-11    模型评估优化
course_system.v1.txt          课程体系草拟        SCN-06 / REQ-12    课程体系交付
skill_point_mapping.v1.txt    知识技能点映射      SCN-06 / REQ-13    知识技能点
project_case.v1.txt           项目案例与资源      SCN-06 / REQ-14    项目案例实践资源
adjustment_advice.v1.txt      专业调整建议        SCN-07 / REQ-15    年度调整建议
report_narrative.v1.txt       分析报告正文        SCN-07 / REQ-16    报告输出

与代码资源目录的关系
--------------------
后端运行时从 backend/src/main/resources/prompts/ 加载模板。
本目录为提示词资产基线（可评审、可版本管理）；新增或更新模板时，
须同步一份到后端 resources/prompts/ 才能被运行时加载。
skill_extract.v1.txt 已在 M0 同步至后端资源目录。

暂不纳入提示词的场景
--------------------
SCN-01 数据采集与清洗、SCN-08 系统管理与安全审计为确定性规则处理，不使用大模型；
向量生成（embedding）通过大模型网关 embedding API 直接调用，不涉及文本提示词模板。
