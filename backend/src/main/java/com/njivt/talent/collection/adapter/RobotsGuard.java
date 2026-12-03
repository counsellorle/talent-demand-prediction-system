package com.njivt.talent.collection.adapter;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * robots.txt 守卫（M7 / INV-09 仅合法公开数据源）。
 *
 * 策略为 fail-closed：无法确认允许时一律拒绝，而不是"先抓了再说"。
 * - 200：按 User-agent: * 段落的 Disallow 前缀匹配；
 * - 404 / 无 robots：视为未声明限制（允许，这是 robots 协议的通行解释）；
 * - 401/403/5xx/超时/解析异常：拒绝（无法确认合规就不抓）。
 * 结果按主机缓存 10 分钟，避免每条记录都发起请求。
 */
public class RobotsGuard {

    private static final long CACHE_TTL_MS = 10 * 60 * 1000L;
    private static final String USER_AGENT = "TalentInsightBot/1.0 (public-data-compliance)";

    private final int timeoutMs;
    private final Map<String, CachedRules> cache = new ConcurrentHashMap<String, CachedRules>();

    public RobotsGuard(int timeoutMs) {
        this.timeoutMs = timeoutMs <= 0 ? 5000 : timeoutMs;
    }

    public boolean isAllowed(String rawUrl) {
        try {
            URL url = new URL(rawUrl);
            String scheme = url.getProtocol();
            if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) {
                return false;
            }
            String hostKey = url.getHost() + (url.getPort() > 0 ? ":" + url.getPort() : "");
            CachedRules cached = cache.get(hostKey);
            if (cached == null || System.currentTimeMillis() - cached.loadedAt > CACHE_TTL_MS) {
                cached = new CachedRules(loadRules(url), System.currentTimeMillis());
                cache.put(hostKey, cached);
            }
            if (cached.denyAll) {
                return false;
            }
            String path = url.getPath() == null || url.getPath().isEmpty() ? "/" : url.getPath();
            for (String prefix : cached.disallow) {
                if (path.startsWith(prefix)) {
                    return false;
                }
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private List<String> loadRules(URL target) {
        HttpURLConnection conn = null;
        try {
            String port = target.getPort() > 0 ? ":" + target.getPort() : "";
            URL robots = new URL(target.getProtocol() + "://" + target.getHost() + port + "/robots.txt");
            conn = (HttpURLConnection) robots.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(timeoutMs);
            conn.setReadTimeout(timeoutMs);
            conn.setRequestProperty("User-Agent", USER_AGENT);
            int code = conn.getResponseCode();
            if (code == 404) {
                return new ArrayList<String>();
            }
            if (code != 200) {
                return denyAll();
            }
            InputStream in = conn.getInputStream();
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            List<String> disallow = new ArrayList<String>();
            boolean inStar = false;
            String line;
            while ((line = reader.readLine()) != null) {
                int hash = line.indexOf('#');
                if (hash >= 0) {
                    line = line.substring(0, hash);
                }
                line = line.trim();
                if (line.isEmpty()) {
                    continue;
                }
                int colon = line.indexOf(':');
                if (colon < 0) {
                    continue;
                }
                String key = line.substring(0, colon).trim().toLowerCase();
                String value = line.substring(colon + 1).trim();
                if ("user-agent".equals(key)) {
                    inStar = "*".equals(value);
                } else if (inStar && "disallow".equals(key) && !value.isEmpty()) {
                    disallow.add(value);
                }
            }
            reader.close();
            return disallow;
        } catch (Exception e) {
            return denyAll();
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private List<String> denyAll() {
        List<String> all = new ArrayList<String>();
        all.add("/");
        return all;
    }

    private static final class CachedRules {
        private final List<String> disallow;
        private final long loadedAt;
        private final boolean denyAll;

        private CachedRules(List<String> disallow, long loadedAt) {
            this.disallow = disallow;
            this.loadedAt = loadedAt;
            this.denyAll = disallow.size() == 1 && "/".equals(disallow.get(0));
        }
    }
}
