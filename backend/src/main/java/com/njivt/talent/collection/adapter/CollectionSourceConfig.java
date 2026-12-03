package com.njivt.talent.collection.adapter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 采集数据源配置（M7）：由 collection_task.source_config 的 JSON 解析而来。
 * 只描述"从哪里取、怎么取"，不承载任何账号密钥；凭据一律走环境变量（避免入库泄露）。
 */
public class CollectionSourceConfig {

    public static final String ADAPTER_EXCEL = "EXCEL_DATASET";
    public static final String ADAPTER_CSV = "CSV_DATASET";
    public static final String ADAPTER_HTTP = "HTTP_JSON";

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private String adapter;
    private String path;
    private String url;
    private String sheet;
    private String encoding = "UTF-8";
    private int headerRow = 0;
    private int limit = 20000;
    /** 字段名 -> 源列名（用于源表列名与规范字段差异较大时显式指定）。 */
    private Map<String, String> columns = new LinkedHashMap<String, String>();

    public static CollectionSourceConfig parse(String json) {
        CollectionSourceConfig config = new CollectionSourceConfig();
        if (json == null || json.trim().isEmpty()) {
            throw new IllegalArgumentException("数据源配置为空：请在任务中填写 sourceConfig（path 或 url）");
        }
        try {
            JsonNode root = MAPPER.readTree(json);
            config.adapter = text(root, "adapter");
            config.path = text(root, "path");
            config.url = text(root, "url");
            config.sheet = text(root, "sheet");
            String enc = text(root, "encoding");
            if (enc != null) {
                config.encoding = enc;
            }
            if (root.hasNonNull("headerRow")) {
                config.headerRow = root.get("headerRow").asInt(0);
            }
            if (root.hasNonNull("limit")) {
                config.limit = root.get("limit").asInt(20000);
            }
            JsonNode cols = root.get("columns");
            if (cols != null && cols.isObject()) {
                java.util.Iterator<String> it = cols.fieldNames();
                while (it.hasNext()) {
                    String field = it.next();
                    config.columns.put(field, cols.get(field).asText());
                }
            }
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("数据源配置不是合法 JSON: " + e.getMessage(), e);
        }
        config.adapter = config.resolveAdapter();
        return config;
    }

    /** 未显式指定 adapter 时按文件扩展名/URL 推断，避免前端漏填即无法执行。 */
    public String resolveAdapter() {
        if (adapter != null && !adapter.trim().isEmpty()) {
            return adapter.trim().toUpperCase();
        }
        if (path != null) {
            String lower = path.toLowerCase();
            if (lower.endsWith(".xlsx") || lower.endsWith(".xls")) {
                return ADAPTER_EXCEL;
            }
            if (lower.endsWith(".csv") || lower.endsWith(".tsv")) {
                return ADAPTER_CSV;
            }
        }
        if (url != null && !url.trim().isEmpty()) {
            return ADAPTER_HTTP;
        }
        throw new IllegalArgumentException("无法推断数据源类型：请提供 adapter，或给出可识别的 path/url");
    }

    private static String text(JsonNode root, String field) {
        JsonNode node = root.get(field);
        if (node == null || node.isNull()) {
            return null;
        }
        String v = node.asText();
        return v == null || v.trim().isEmpty() ? null : v.trim();
    }

    public String getAdapter() { return adapter; }
    public void setAdapter(String adapter) { this.adapter = adapter; }
    public String getPath() { return path; }
    public void setPath(String path) { this.path = path; }
    public String getUrl() { return url; }
    public void setUrl(String url) { this.url = url; }
    public String getSheet() { return sheet; }
    public void setSheet(String sheet) { this.sheet = sheet; }
    public String getEncoding() { return encoding; }
    public void setEncoding(String encoding) { this.encoding = encoding; }
    public int getHeaderRow() { return headerRow; }
    public void setHeaderRow(int headerRow) { this.headerRow = headerRow; }
    public int getLimit() { return limit; }
    public void setLimit(int limit) { this.limit = limit; }
    public Map<String, String> getColumns() { return columns; }
    public void setColumns(Map<String, String> columns) { this.columns = columns; }
}
