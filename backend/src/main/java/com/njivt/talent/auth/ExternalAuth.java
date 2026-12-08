package com.njivt.talent.auth;

import javax.servlet.http.HttpServletRequest;

/**
 * P1 / AC-26/27：外部 API 调用的一次性认证标记。
 *
 * <p>{@code ApiKeyAuthFilter} 校验 X-API-Key 通过后，把本标记写入 request attribute；
 * 后续 {@link JwtAuthFilter}（不再要求 Bearer 令牌）与 {@link EndpointPermissionFilter}
 * （不再要求令牌角色，因为白名单本身已限定外部可调端点）据此放行。</p>
 *
 * <p>只认 request attribute，不认请求头：否则任何调用方都能自封"已认证"。</p>
 */
public final class ExternalAuth {

    /** 标记名（request attribute）。 */
    public static final String ATTRIBUTE = "auth.apiKey";

    private ExternalAuth() {
    }

    /** 本次请求是否已通过外部 API Key 认证。 */
    public static boolean isAuthenticated(HttpServletRequest request) {
        return request != null && Boolean.TRUE.equals(request.getAttribute(ATTRIBUTE));
    }
}
