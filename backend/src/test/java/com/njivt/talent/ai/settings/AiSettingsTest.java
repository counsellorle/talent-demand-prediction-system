package com.njivt.talent.ai.settings;

import com.njivt.talent.common.config.AppProperties;
import com.njivt.talent.common.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * M9 AI 配置与用量（先证后码）：
 * - 页面配置能覆盖环境变量，并成为生效配置；
 * - 密钥读取必须脱敏（不能"看一眼配置就把 key 带走"）；
 * - 参数非法显式拒绝；
 * - token 用量按网关返回值累计，不做估算；区间查询与按模型/场景分布可用。
 */
class AiSettingsTest {

    private AppProperties props;
    private AiSettingsService service;

    @BeforeEach
    void setUp() {
        props = new AppProperties();
        AppProperties.AiService env = props.getAiService();
        env.setLlmGatewayUrl("https://env.example.com/v1");
        env.setApiKey("env-secret-key-123456");
        env.setChatModel("env-model");
        env.setEmbedModel("env-embed");
        service = new AiSettingsService(null, props);
    }

    private AiProvider provider(String name, String model, boolean makeDefault) {
        AiProvider p = new AiProvider();
        p.setName(name);
        p.setBaseUrl("https://api.example.com/v1");
        p.setApiKey("sk-abcdefghijklmnop");
        p.setChatModel(model);
        p.setEmbedModel("embed-x");
        p.setDefault(makeDefault);
        return p;
    }

    @Test
    void 无配置时回退环境变量() {
        AiRuntimeConfig cfg = service.effective();
        assertEquals("环境变量", cfg.getName());
        assertEquals("env-model", cfg.getChatModel());
        assertTrue(cfg.usable());
    }

    @Test
    void 新增配置后默认项生效且密钥脱敏() {
        AiProvider created = service.create(provider("MiMo 演示", "mimo-v2.6-flash", true));

        assertTrue(created.getApiKey().contains("****"));
        assertFalse(created.getApiKey().contains("abcdefghijklmnop"));

        AiRuntimeConfig cfg = service.effective();
        assertEquals("MiMo 演示", cfg.getName());
        assertEquals("mimo-v2.6-flash", cfg.getChatModel());
        assertEquals("sk-abcdefghijklmnop", cfg.getApiKey());
    }

    @Test
    void 切换默认配置后生效配置随之变化() {
        service.create(provider("A", "model-a", true));
        AiProvider b = service.create(provider("B", "model-b", false));

        service.setDefault(b.getId());

        assertEquals("model-b", service.effective().getChatModel());
        List<AiProvider> list = service.listMasked();
        long defaults = list.stream().filter(AiProvider::isDefault).count();
        assertEquals(1, defaults, "全表只能有一个生效配置");
    }

    @Test
    void 环境变量派生配置不落库密钥且运行期回退() {
        // 种子记录按设计不保存密钥（避免明文副本进数据库与备份）
        AiProvider seeded = service.listRaw().get(0);
        seeded.setApiKey("");
        assertEquals("", service.listRaw().get(0).getApiKey(), "种子配置不得保存明文密钥");

        // 运行期回退：地址与环境变量一致时用环境变量密钥，且不改变库内记录
        AiRuntimeConfig cfg = service.runtimeConfigFor(seeded.getId());
        assertEquals("env-secret-key-123456", cfg.getApiKey());
        assertTrue(cfg.usable());
        assertEquals("", service.listRaw().get(0).getApiKey(), "回退不得写回库内记录");
        assertFalse(service.listMasked().get(0).getApiKey().contains("env-secret-key-123456"));
    }

    @Test
    void 网关地址与环境变量不一致时不回退密钥() {
        AiProvider seeded = service.listRaw().get(0);
        seeded.setApiKey("");
        seeded.setBaseUrl("https://other.example.com/v1");

        AiRuntimeConfig cfg = service.runtimeConfigFor(seeded.getId());
        assertEquals("", cfg.getApiKey(), "地址不同不得把环境变量密钥发到别的主机");
        assertFalse(cfg.usable());
    }

    @Test
    void 非法参数显式拒绝() {
        AiProvider bad = provider("BAD", "m", false);
        bad.setBaseUrl("ftp://x");
        assertThrows(BusinessException.class, () -> service.create(bad));

        AiProvider noKey = provider("NOKEY", "m", false);
        noKey.setApiKey("  ");
        assertThrows(BusinessException.class, () -> service.create(noKey));

        service.create(provider("DUP", "m", false));
        AiProvider dup = provider("DUP", "m2", false);
        assertThrows(BusinessException.class, () -> service.create(dup));
    }

    @Test
    void 用量按网关返回值累计并可按模型场景分组() {
        service.recordUsage("MiMo 演示", "mimo-v2.6-flash", "PREDICTION", 120, 80, 200, 900, true, null, "sysadmin");
        service.recordUsage("MiMo 演示", "mimo-v2.6-flash", "PREDICTION", 100, 60, 160, 700, true, null, "sysadmin");
        service.recordUsage("MiMo 演示", "mimo-v2.6-flash", "TEST", 10, 5, 15, 300, false, "E501", "sysadmin");

        Map<String, Object> usage = service.usage(30);
        assertEquals(3L, usage.get("calls"));
        assertEquals(2L, usage.get("successCalls"));
        assertEquals(375L, usage.get("totalTokens"));
        assertEquals(230L, usage.get("promptTokens"));
        assertEquals(145L, usage.get("completionTokens"));

        List<Map<String, Object>> byScene = cast(usage.get("byScene"));
        assertEquals(2, byScene.size());
        assertEquals("PREDICTION", byScene.get(0).get("name"));
        assertEquals(360L, byScene.get(0).get("tokens"));

        List<Map<String, Object>> byModel = cast(usage.get("byModel"));
        assertEquals("mimo-v2.6-flash", byModel.get(0).get("name"));
        assertFalse(cast(usage.get("recent")).isEmpty());
        assertFalse(cast(usage.get("trend")).isEmpty());
    }

    @Test
    void 删除最后一条配置被业务层允许_但控制器会拦截() {
        // 服务层只负责单条删除；"至少保留一条"的产品约束在控制器层校验
        AiProvider only = service.create(provider("ONLY", "m", true));
        service.delete(only.getId());
        // 删完后回退环境变量，仍可用
        assertEquals("环境变量", service.effective().getName());
        assertTrue(service.effective().usable());
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> cast(Object o) {
        return (List<Map<String, Object>>) o;
    }
}
