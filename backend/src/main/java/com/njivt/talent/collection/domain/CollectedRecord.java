package com.njivt.talent.collection.domain;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 采集归一化记录（M7）：不同数据源（Excel/CSV/HTTP JSON）的字段差异在适配器层收敛到本对象，
 * 入库服务只处理这一种结构，避免"每接一个源就改一次入库逻辑"。
 * 溯源（INV-01）由 sourceRef 承载：数据集类源记录"文件#行号"，HTTP 源记录"URL#序号"。
 */
public class CollectedRecord {

    private String enterpriseName;
    private String positionName;
    private String province;
    private String city;
    private String region;
    private String industry;
    private BigDecimal salaryMin;
    private BigDecimal salaryMax;
    /** 原始薪资文本（如 "15-20K·13薪"），保留以便人工核对解析是否正确。 */
    private String salaryRaw;
    private String education;
    private String experience;
    private Integer headcount;
    private LocalDate demandDate;
    private String jobCategory;
    private String description;
    private String sourceRef;

    /** 入库前最小校验：企业名与岗位名缺一不可，否则计入拒绝条数并保留原因。 */
    public boolean isUsable() {
        return notBlank(enterpriseName) && notBlank(positionName);
    }

    public String rejectReason() {
        if (!notBlank(enterpriseName)) {
            return "缺少企业名称";
        }
        if (!notBlank(positionName)) {
            return "缺少岗位名称";
        }
        return null;
    }

    private static boolean notBlank(String v) {
        return v != null && !v.trim().isEmpty();
    }

    public String getEnterpriseName() { return enterpriseName; }
    public void setEnterpriseName(String v) { this.enterpriseName = v == null ? null : v.trim(); }
    public String getPositionName() { return positionName; }
    public void setPositionName(String v) { this.positionName = v == null ? null : v.trim(); }
    public String getProvince() { return province; }
    public void setProvince(String v) { this.province = v == null ? null : v.trim(); }
    public String getCity() { return city; }
    public void setCity(String v) { this.city = v == null ? null : v.trim(); }
    public String getRegion() { return region; }
    public void setRegion(String v) { this.region = v == null ? null : v.trim(); }
    public String getIndustry() { return industry; }
    public void setIndustry(String v) { this.industry = v == null ? null : v.trim(); }
    public BigDecimal getSalaryMin() { return salaryMin; }
    public void setSalaryMin(BigDecimal v) { this.salaryMin = v; }
    public BigDecimal getSalaryMax() { return salaryMax; }
    public void setSalaryMax(BigDecimal v) { this.salaryMax = v; }
    public String getSalaryRaw() { return salaryRaw; }
    public void setSalaryRaw(String v) { this.salaryRaw = v == null ? null : v.trim(); }
    public String getEducation() { return education; }
    public void setEducation(String v) { this.education = v == null ? null : v.trim(); }
    public String getExperience() { return experience; }
    public void setExperience(String v) { this.experience = v == null ? null : v.trim(); }
    public Integer getHeadcount() { return headcount; }
    public void setHeadcount(Integer v) { this.headcount = v; }
    public LocalDate getDemandDate() { return demandDate; }
    public void setDemandDate(LocalDate v) { this.demandDate = v; }
    public String getJobCategory() { return jobCategory; }
    public void setJobCategory(String v) { this.jobCategory = v == null ? null : v.trim(); }
    public String getDescription() { return description; }
    public void setDescription(String v) { this.description = v; }
    public String getSourceRef() { return sourceRef; }
    public void setSourceRef(String v) { this.sourceRef = v; }
}
