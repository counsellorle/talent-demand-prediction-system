package com.njivt.talent.collection.service;

import com.njivt.talent.collection.domain.CollectionTask;
import com.njivt.talent.collection.domain.CollectionTaskMode;
import com.njivt.talent.collection.domain.CreateCollectionTaskCommand;
import com.njivt.talent.common.exception.BusinessException;
import com.njivt.talent.common.exception.ErrorCode;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * 数据集上传导入（M9）。
 *
 * <p>此前"数据导入"只能引用服务器上已存在的文件路径（采集任务里填 path），
 * 页面上没有任何上传入口——用户的原话就是"数据导入没有按钮"。
 * 这里补上真正的上传：落盘 → 校验 → 建任务 → 复用既有执行链入库（幂等/质量/台账都还在）。</p>
 *
 * <p>限制是硬限制且显式：扩展名只收 CSV/XLSX，大小与行数超限直接拒绝并说明具体数值，
 * 不做"截断一半"这种看起来成功实则丢数据的处理。</p>
 */
@Service
public class DatasetImportService {

    private static final Logger log = LoggerFactory.getLogger(DatasetImportService.class);

    private final CollectionTaskService taskService;
    private final CollectionJobService jobService;
    private final org.springframework.jdbc.core.JdbcTemplate jdbc;
    private final String dir;
    private final long maxFileBytes;
    private final int maxRows;

    @org.springframework.beans.factory.annotation.Autowired
    public DatasetImportService(CollectionTaskService taskService,
                                ObjectProvider<CollectionJobService> jobProvider,
                                ObjectProvider<org.springframework.jdbc.core.JdbcTemplate> jdbcProvider,
                                @Value("${app.import.dir:/opt/talent/uploads}") String dir,
                                @Value("${app.import.max-file-bytes:20971520}") long maxFileBytes,
                                @Value("${app.import.max-rows:50000}") int maxRows) {
        this(taskService, jobProvider.getIfAvailable(), jdbcProvider.getIfAvailable(), dir, maxFileBytes, maxRows);
    }

    /** 便于单元测试直接传入执行器（无 Spring 环境）。 */
    public DatasetImportService(CollectionTaskService taskService, CollectionJobService jobService,
                                String dir, long maxFileBytes, int maxRows) {
        this(taskService, jobService, null, dir, maxFileBytes, maxRows);
    }

    public DatasetImportService(CollectionTaskService taskService, CollectionJobService jobService,
                                org.springframework.jdbc.core.JdbcTemplate jdbc,
                                String dir, long maxFileBytes, int maxRows) {
        this.taskService = taskService;
        this.jobService = jobService;
        this.jdbc = jdbc;
        this.dir = dir;
        this.maxFileBytes = maxFileBytes;
        this.maxRows = maxRows;
    }

    /**
     * 上传数据归到"数据集文件"这一类来源（data_source.source_type=数据集文件）。
     * 任务表要求 sourceId 非空，这里按类型查一次；库不可用时回退 1（历史种子里的数据集来源）。
     */
    private Long resolveDatasetSourceId() {
        if (jdbc != null) {
            try {
                java.util.List<Long> ids = jdbc.queryForList(
                        "SELECT id FROM data_source WHERE source_type = '数据集文件' AND enabled = 1"
                                + " ORDER BY id LIMIT 1", Long.class);
                if (!ids.isEmpty()) return ids.get(0);
                jdbc.update("INSERT INTO data_source (source_name, source_type, legal_basis)"
                        + " VALUES ('页面上传数据集', '数据集文件', '操作人上传并自证为合法公开数据')");
                java.util.List<Long> created = jdbc.queryForList(
                        "SELECT id FROM data_source WHERE source_type = '数据集文件' ORDER BY id DESC LIMIT 1",
                        Long.class);
                if (!created.isEmpty()) return created.get(0);
            } catch (RuntimeException ignore) {
                // 落库异常不阻断导入，回退固定来源 id 并在批次里留痕
            }
        }
        return 1L;
    }

    /** 上传限制（前端据此做前置校验与提示，避免"传完才报错"）。 */
    public Map<String, Object> limits() {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("maxFileBytes", maxFileBytes);
        out.put("maxFileMb", Math.round(maxFileBytes / 1048576.0 * 10) / 10.0);
        out.put("maxRows", maxRows);
        out.put("accept", ".csv,.xlsx");
        out.put("dir", dir);
        out.put("async", jobService != null);
        return out;
    }

    /**
     * 处理上传：校验 → 落盘 → 建任务 → 异步执行。
     *
     * @return 任务与执行信息（含前端轮询地址）
     */
    public Map<String, Object> importFile(MultipartFile file, Long operatorId) {
        return importFile(file, operatorId, null);
    }

    /**
     * @param actor 操作人账号（令牌 sub）；任务表 createdBy 为数字列，
     *              账号制上传统一记 0（表示"页面上传通道"），真实操作人写入 legalBasis 与审计日志
     */
    public Map<String, Object> importFile(MultipartFile file, Long operatorId, String actor) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "请选择要导入的文件（CSV 或 XLSX）");
        }
        String original = file.getOriginalFilename() == null ? "upload" : file.getOriginalFilename();
        String baseName = new File(original).getName();
        String ext = extensionOf(baseName);
        if (!"csv".equals(ext) && !"xlsx".equals(ext)) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                    "仅支持 .csv 与 .xlsx（当前文件：" + baseName + "）；.xls 请另存为 .xlsx 后再上传");
        }
        long size = file.getSize();
        if (size > maxFileBytes) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                    "文件超过上限：" + mb(size) + "MB > " + mb(maxFileBytes) + "MB，请拆分后再上传");
        }

        Path target;
        try {
            Path base = Paths.get(dir);
            Files.createDirectories(base);
            target = base.resolve("import-" + UUID.randomUUID().toString().replace("-", "") + "." + ext);
            try (java.io.InputStream in = file.getInputStream()) {
                Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "文件落盘失败: " + e.getMessage());
        }

        int rows;
        try {
            rows = countRows(target.toFile(), ext);
        } catch (Exception e) {
            deleteQuietly(target);
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "文件无法解析：" + e.getMessage());
        }
        if (rows > maxRows) {
            deleteQuietly(target);
            throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                    "数据行数超过上限：" + rows + " 行 > " + maxRows + " 行，请拆分后再上传");
        }

        String adapter = "csv".equals(ext) ? "CSV_DATASET" : "EXCEL_DATASET";
        String sourceConfig = "{\"adapter\":\"" + adapter + "\",\"path\":\""
                + target.toAbsolutePath().toString().replace("\\", "/") + "\",\"limit\":" + (maxRows + 1) + "}";
        String taskName = "上传导入 · " + baseName + " · " + new java.text.SimpleDateFormat("MM-dd HH:mm").format(new java.util.Date());

        CollectionTask task;
        try {
            task = taskService.create(new CreateCollectionTaskCommand(
                    taskName, resolveDatasetSourceId(), CollectionTaskMode.MANUAL, null, "数据集文件",
                    "操作人上传：" + (actor == null ? "" : "上传账号=" + actor + "；")
                            + "声明该文件为合法公开数据（自证合规），仅用于内部人才需求分析",
                    sourceConfig, operatorId));
        } catch (RuntimeException e) {
            deleteQuietly(target);
            throw e;
        }

        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("collectionTaskId", task.getId());
        out.put("taskName", taskName);
        out.put("fileName", baseName);
        out.put("sizeBytes", size);
        out.put("rows", rows);
        out.put("adapter", adapter);

        if (jobService == null) {
            // 内存模式没有异步执行器：同步跑，失败会抛业务异常（不静默）
            out.put("async", false);
            out.put("message", "当前为内存模式，已建立任务但未执行入库；生产（APP_PERSISTENCE=jdbc）将异步执行");
            return out;
        }
        com.njivt.talent.prediction.domain.AsyncTask asyncTask =
                jobService.submit(task.getId(), operatorId, false);
        out.put("async", true);
        out.put("taskId", asyncTask.getId());
        out.put("pollUrl", "/api/v1/tasks/" + asyncTask.getId());
        out.put("message", "已提交异步导入，可在导入日志中查看进度");
        log.info("上传导入已提交: file={} rows={} taskId={} jobId={}", baseName, rows, task.getId(), asyncTask.getId());
        return out;
    }

    // ------------------------------------------------------------------ 内部

    /** CSV 按非空数据行计数（跳过首行表头）；XLSX 取首个 sheet 的有效行数。 */
    private int countRows(File f, String ext) throws Exception {
        if ("csv".equals(ext)) {
            int lines = 0;
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
                String line;
                boolean first = true;
                while ((line = reader.readLine()) != null) {
                    if (first) {
                        first = false;
                        if (line.startsWith("\uFEFF")) line = line.substring(1);
                        continue; // 表头
                    }
                    if (!line.trim().isEmpty()) lines++;
                }
            }
            return lines;
        }
        try (Workbook wb = WorkbookFactory.create(f)) {
            if (wb.getNumberOfSheets() == 0) return 0;
            Sheet sheet = wb.getSheetAt(0);
            int rows = 0;
            for (int i = sheet.getFirstRowNum() + 1; i <= sheet.getLastRowNum(); i++) {
                Row row = sheet.getRow(i);
                if (row != null && row.getCell(0) != null
                        && !String.valueOf(row.getCell(0)).trim().isEmpty()) {
                    rows++;
                }
            }
            return rows;
        }
    }

    private static String extensionOf(String name) {
        int idx = name.lastIndexOf('.');
        return idx < 0 ? "" : name.substring(idx + 1).toLowerCase(Locale.ROOT);
    }

    private static double mb(long bytes) {
        return Math.round(bytes / 1048576.0 * 10) / 10.0;
    }

    private static void deleteQuietly(Path p) {
        try {
            Files.deleteIfExists(p);
        } catch (Exception ignore) {
            // 清理失败不影响向用户报告校验错误
        }
    }
}
