package com.njivt.talent.report.domain;

import java.util.List;

/**
 * 报告内容模型：导出器消费的中性结构（不含 HTTP 类型，ADR-02）。
 * 包含标题/周期/章节/表格明细/来源链路；来源链路用于 INV-11 可追溯。
 */
public class ReportContent {
    private String title;
    private String period;
    private List<String> sourceRefs;
    private List<Section> sections;
    private List<String> tableHeaders;
    private List<List<String>> tableRows;

    /** 报告章节：标题 + 段落列表。 */
    public static class Section {
        private String heading;
        private List<String> paragraphs;
        public String getHeading() { return heading; }
        public void setHeading(String v) { this.heading = v; }
        public List<String> getParagraphs() { return paragraphs; }
        public void setParagraphs(List<String> v) { this.paragraphs = v; }
    }

    public String getTitle() { return title; }
    public void setTitle(String v) { this.title = v; }
    public String getPeriod() { return period; }
    public void setPeriod(String v) { this.period = v; }
    public List<String> getSourceRefs() { return sourceRefs; }
    public void setSourceRefs(List<String> v) { this.sourceRefs = v; }
    public List<Section> getSections() { return sections; }
    public void setSections(List<Section> v) { this.sections = v; }
    public List<String> getTableHeaders() { return tableHeaders; }
    public void setTableHeaders(List<String> v) { this.tableHeaders = v; }
    public List<List<String>> getTableRows() { return tableRows; }
    public void setTableRows(List<List<String>> v) { this.tableRows = v; }
}
