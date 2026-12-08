package com.njivt.talent.auth;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * P0（AC-31 角色不可伪造 / 越权拒绝）：端点 → 权限映射表（先证后码）。
 *
 * 规则只有一处：业务端点必须显式登记权限；未登记即拒绝（默认拒绝，新增端点不会默默裸奔）。
 * 三员域（账号/角色/审计/大模型）在控制器内自行校验，这里标记 CONTROLLER 放行。
 */
class EndpointAccessPolicyTest {

    @Test
    void 登录与刷新是公开端点() {
        assertEquals(EndpointAccessPolicy.Kind.PUBLIC,
                EndpointAccessPolicy.decide("POST", "/api/v1/auth/login").getKind());
        assertEquals(EndpointAccessPolicy.Kind.PUBLIC,
                EndpointAccessPolicy.decide("POST", "/api/v1/auth/refresh").getKind());
    }

    @Test
    void 概览与需求分析要求分析查看权限() {
        for (String p : new String[]{"/api/v1/overview/summary", "/api/v1/overview/demand",
                "/api/v1/overview/filters", "/api/v1/analytics/prediction"}) {
            EndpointAccessPolicy.Decision d = EndpointAccessPolicy.decide("GET", p);
            assertEquals(EndpointAccessPolicy.Kind.PERMISSION, d.getKind(), p);
            assertNotNull(d.getPermission(), p);
        }
        assertEquals(Permission.ANALYSIS_VIEW,
                EndpointAccessPolicy.decide("GET", "/api/v1/overview/summary").getPermission());
        assertEquals(Permission.PREDICTION_VIEW,
                EndpointAccessPolicy.decide("GET", "/api/v1/analytics/prediction").getPermission());
    }

    @Test
    void 课程与知识点写入要求课程审批权限() {
        assertEquals(Permission.COURSE_UPDATE_APPROVE,
                EndpointAccessPolicy.decide("POST", "/api/v1/courses").getPermission());
        assertEquals(Permission.COURSE_UPDATE_APPROVE,
                EndpointAccessPolicy.decide("POST", "/api/v1/knowledge-points").getPermission());
        assertEquals(Permission.COURSE_UPDATE_APPROVE,
                EndpointAccessPolicy.decide("POST", "/api/v1/curriculum/knowledge-points/map").getPermission());
    }

    @Test
    void 课程更新建议按提交与审批分别要求权限() {
        assertEquals(Permission.COURSE_UPDATE_SUBMIT,
                EndpointAccessPolicy.decide("POST", "/api/v1/course-updates").getPermission());
        assertEquals(Permission.COURSE_UPDATE_APPROVE,
                EndpointAccessPolicy.decide("POST", "/api/v1/course-updates/7/approve").getPermission());
    }

    @Test
    void 采集与导入要求采集配置权限() {
        assertEquals(Permission.COLLECTION_CONFIG,
                EndpointAccessPolicy.decide("POST", "/api/v1/collection/tasks").getPermission());
        assertEquals(Permission.COLLECTION_CONFIG,
                EndpointAccessPolicy.decide("POST", "/api/v1/collection/tasks/3/run").getPermission());
        assertEquals(Permission.COLLECTION_CONFIG,
                EndpointAccessPolicy.decide("POST", "/api/v1/collection/import").getPermission());
    }

    @Test
    void 标签校正要求校正权限而查询只要求查看() {
        assertEquals(Permission.TAG_CORRECT,
                EndpointAccessPolicy.decide("PATCH", "/api/v1/tags/15").getPermission());
        assertEquals(Permission.ANALYSIS_VIEW,
                EndpointAccessPolicy.decide("GET", "/api/v1/tags").getPermission());
    }

    @Test
    void 报告生成要求编制权限而下载要求下载权限() {
        assertEquals(Permission.REPORT_COMPILE,
                EndpointAccessPolicy.decide("POST", "/api/v1/reports").getPermission());
        assertEquals(Permission.REPORT_COMPILE,
                EndpointAccessPolicy.decide("POST", "/api/v1/reports/annual/generate").getPermission());
        assertEquals(Permission.RESOURCE_DOWNLOAD,
                EndpointAccessPolicy.decide("GET", "/api/v1/reports/9/download").getPermission());
    }

    @Test
    void 三员域端点由控制器自行校验() {
        assertEquals(EndpointAccessPolicy.Kind.CONTROLLER,
                EndpointAccessPolicy.decide("GET", "/api/v1/accounts").getKind());
        assertEquals(EndpointAccessPolicy.Kind.CONTROLLER,
                EndpointAccessPolicy.decide("DELETE", "/api/v1/accounts/2").getKind());
        assertEquals(EndpointAccessPolicy.Kind.CONTROLLER,
                EndpointAccessPolicy.decide("GET", "/api/v1/audit/logs").getKind());
        assertEquals(EndpointAccessPolicy.Kind.CONTROLLER,
                EndpointAccessPolicy.decide("PUT", "/api/v1/ai/providers/1").getKind());
    }

    @Test
    void 未登记端点默认拒绝() {
        assertEquals(EndpointAccessPolicy.Kind.DENY,
                EndpointAccessPolicy.decide("GET", "/api/v1/not-registered").getKind());
        // 方法不匹配也算未登记：不能用 GET 打写入端点
        assertEquals(EndpointAccessPolicy.Kind.DENY,
                EndpointAccessPolicy.decide("GET", "/api/v1/courses/create").getKind());
    }
}
