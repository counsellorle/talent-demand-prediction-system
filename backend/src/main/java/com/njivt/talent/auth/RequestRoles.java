package com.njivt.talent.auth;

import javax.servlet.http.HttpServletRequest;
import java.util.Collection;

/**
 * P0 / AC-31：可信角色提取的唯一入口。
 *
 * <p>角色只来自 {@link JwtAuthFilter} 解析令牌后写入的 request attribute；
 * 绝不读取请求参数（历史实现回退 `?role=` 等于允许任意调用方自封管理员）。</p>
 */
public final class RequestRoles {

    private RequestRoles() {
    }

    /** 当前请求的可信角色；无令牌/属性缺失/角色非法均返回 null（由调用方按越权拒绝处理）。 */
    public static Role roleOf(HttpServletRequest request) {
        if (request == null) return null;
        Object roles = request.getAttribute(JwtAuthFilter.ROLES_ATTRIBUTE);
        if (!(roles instanceof Collection) || ((Collection<?>) roles).isEmpty()) {
            return null;
        }
        Object first = ((Collection<?>) roles).iterator().next();
        try {
            return Role.parse(String.valueOf(first));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
