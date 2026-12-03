package com.njivt.talent.collection.adapter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.njivt.talent.collection.domain.CollectedRecord;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 公开站点 JSON 接口适配器（M7）。
 *
 * 合规链路（缺一不可，任一不满足即拒绝执行）：
 * 1. 协议仅限 http/https；
 * 2. 主机必须在白名单 app.collection.allowed-hosts 内（默认空即全部拒绝，避免误配放开全网）；
 * 3. 抓取前检查 robots.txt（RobotsGuard，fail-closed）。
 *
 * 结构约定：响应为 JSON 数组，或对象内 data/records/items/list/results 数组；
 * 每项字段按 TabularRecordMapper 的别名表归一化（支持中英文列名）。
 */
public class HttpJsonFeedAdapter implements CollectionSourceAdapter {

    private static final String USER_AGENT = "TalentInsightBot/1.0 (public-data-compliance)";
    private static final String[] ARRAY_FIELDS = {"data", "records", "items", "list", "results", "rows"};

    private final RobotsGuard robotsGuard;
    private final Set<String> allowedHosts;
    private final int timeoutMs;
    private final ObjectMapper mapper = new ObjectMapper();

    public HttpJsonFeedAdapter(RobotsGuard robotsGuard, Set<String> allowedHosts, int timeoutMs) {
        this.robotsGuard = robotsGuard;
        this.allowedHosts = allowedHosts;
        this.timeoutMs = timeoutMs <= 0 ? 10000 : timeoutMs;
    }

    @Override
    public String adapter() {
        return CollectionSourceConfig.ADAPTER_HTTP;
    }

    @Override
    public FetchResult fetch(CollectionSourceConfig config) throws Exception {
        if (config.getUrl() == null) {
            throw new IllegalArgumentException("HTTP 数据源需要提供 url");
        }
        URL url = new URL(config.getUrl());
        if (!"http".equalsIgnoreCase(url.getProtocol()) && !"https".equalsIgnoreCase(url.getProtocol())) {
            throw new IllegalArgumentException("仅支持 http/https 数据源: " + config.getUrl());
        }
        if (allowedHosts == null || allowedHosts.isEmpty()) {
            throw new IllegalArgumentException("未配置允许抓取的主机白名单（app.collection.allowed-hosts），拒绝执行");
        }
        if (!allowedHosts.contains(url.getHost())) {
            throw new IllegalArgumentException("主机不在白名单内，拒绝抓取: " + url.getHost());
        }
        if (!robotsGuard.isAllowed(config.getUrl())) {
            throw new IllegalArgumentException("robots.txt 不允许抓取该地址（或无法确认允许），已拒绝: " + config.getUrl());
        }

        String body = getWithRetry(url, 2);
        JsonNode root = mapper.readTree(body);
        JsonNode array = extractArray(root);
        if (array == null || !array.isArray()) {
            throw new IllegalStateException("返回结构不可解析：需要 JSON 数组，或 data/records/items/list 数组");
        }

        FetchResult result = new FetchResult();
        result.setSourceRef(url.getHost() + url.getPath());

        List<String> headers = new ArrayList<String>();
        if (array.size() > 0 && array.get(0).isObject()) {
            Iterator<String> names = array.get(0).fieldNames();
            while (names.hasNext()) {
                headers.add(names.next());
            }
        }
        TabularRecordMapper rowMapper = new TabularRecordMapper(headers, config.getColumns());
        if (rowMapper.getFieldToHeader().isEmpty()) {
            throw new IllegalStateException("返回字段无法识别（需含企业/岗位等字段），可通过 columns 指定映射");
        }

        int limit = config.getLimit() <= 0 ? Integer.MAX_VALUE : config.getLimit();
        for (int i = 0; i < array.size() && result.getRecords().size() < limit; i++) {
            JsonNode item = array.get(i);
            if (item == null || !item.isObject()) {
                continue;
            }
            result.setRawCount(result.getRawCount() + 1);
            Map<String, String> row = new LinkedHashMap<String, String>();
            Iterator<Map.Entry<String, JsonNode>> fields = item.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> field = fields.next();
                JsonNode v = field.getValue();
                String text = v == null || v.isNull() ? null : (v.isValueNode() ? v.asText() : v.toString());
                row.put(field.getKey(), text);
            }
            CollectedRecord record = rowMapper.map(row);
            record.setSourceRef(url + "#" + (i + 1));
            if (record.isUsable()) {
                result.add(record);
            } else {
                result.reject();
                result.warn("第 " + (i + 1) + " 项被拒绝：" + record.rejectReason());
            }
        }
        return result;
    }

    private JsonNode extractArray(JsonNode root) {
        if (root == null) {
            return null;
        }
        if (root.isArray()) {
            return root;
        }
        for (String field : ARRAY_FIELDS) {
            JsonNode node = root.get(field);
            if (node != null && node.isArray()) {
                return node;
            }
        }
        return null;
    }

    /** 有限重试：仅对 5xx 与 IO 异常重试 1 次；4xx 直接失败（不重试无意义请求）。 */
    private String getWithRetry(URL url, int retries) throws Exception {
        Exception last = null;
        for (int attempt = 0; attempt <= retries; attempt++) {
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(timeoutMs);
                conn.setReadTimeout(timeoutMs);
                conn.setRequestProperty("User-Agent", USER_AGENT);
                conn.setRequestProperty("Accept", "application/json");
                int code = conn.getResponseCode();
                if (code >= 200 && code < 300) {
                    return read(conn.getInputStream());
                }
                if (code < 500) {
                    throw new IllegalStateException("数据源返回 HTTP " + code + "，不重试: " + url);
                }
                last = new IllegalStateException("数据源返回 HTTP " + code + ": " + url);
            } catch (IllegalStateException e) {
                throw e;
            } catch (Exception e) {
                last = e;
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
            }
        }
        throw new IllegalStateException("数据源不可达（已重试 " + retries + " 次）: " + url
                + (last == null ? "" : "，" + last.getMessage()), last);
    }

    private String read(InputStream in) throws Exception {
        BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        char[] buf = new char[4096];
        int n;
        while ((n = reader.read(buf)) >= 0) {
            sb.append(buf, 0, n);
        }
        reader.close();
        return sb.toString();
    }
}
