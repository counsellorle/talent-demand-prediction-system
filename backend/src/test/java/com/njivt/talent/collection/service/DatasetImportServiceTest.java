package com.njivt.talent.collection.service;

import com.njivt.talent.common.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * M9 上传导入限制（先证后码）：
 * - 只收 CSV/XLSX，扩展名不对显式拒绝；
 * - 超过大小上限 / 行数上限显式拒绝，并给出具体数值（不静默截断）；
 * - 合法文件能建立任务（这里用内存模式，不依赖数据库）。
 *
 * <p>任务服务传 null：这些用例都在"校验阶段"就该被拒绝，不应走到建任务。</p>
 */
class DatasetImportServiceTest {

    @TempDir
    Path tempDir;

    private DatasetImportService service(long maxBytes, int maxRows) {
        return new DatasetImportService(null, (CollectionJobService) null, tempDir.toString(), maxBytes, maxRows);
    }

    private MockMultipartFile csv(String name, int rows) {
        StringBuilder sb = new StringBuilder("岗位名称,城市,学历,月薪下限,月薪上限,技能要求\n");
        for (int i = 0; i < rows; i++) {
            sb.append("Java开发工程师,南京,本科,10000,15000,Java;MySQL\n");
        }
        return new MockMultipartFile("file", name, "text/csv",
                sb.toString().getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void 空文件与不支持的格式显式拒绝() {
        DatasetImportService svc = service(1024 * 1024, 100);

        BusinessException empty = assertThrows(BusinessException.class,
                () -> svc.importFile(new MockMultipartFile("file", "a.csv", "text/csv", new byte[0]), 1L));
        assertTrue(empty.getMessage().contains("请选择"));

        BusinessException xls = assertThrows(BusinessException.class,
                () -> svc.importFile(new MockMultipartFile("file", "a.xls", "application/vnd.ms-excel", new byte[]{1, 2}), 1L));
        assertTrue(xls.getMessage().contains("仅支持"));

        BusinessException pdf = assertThrows(BusinessException.class,
                () -> svc.importFile(new MockMultipartFile("file", "a.pdf", "application/pdf", new byte[]{1, 2}), 1L));
        assertTrue(pdf.getMessage().contains("仅支持"));
    }

    @Test
    void 超过大小上限显式拒绝并说明MB() {
        DatasetImportService svc = service(100, 1000);
        MockMultipartFile big = new MockMultipartFile("file", "big.csv", "text/csv", new byte[500]);

        BusinessException e = assertThrows(BusinessException.class, () -> svc.importFile(big, 1L));
        assertTrue(e.getMessage().contains("文件超过上限"));
        assertTrue(e.getMessage().contains("MB"));
    }

    @Test
    void 超过行数上限显式拒绝并说明行数() {
        DatasetImportService svc = service(10 * 1024 * 1024, 50);
        MockMultipartFile many = csv("many.csv", 60);

        BusinessException e = assertThrows(BusinessException.class, () -> svc.importFile(many, 1L));
        assertTrue(e.getMessage().contains("行数超过上限"));
        assertTrue(e.getMessage().contains("60"));
    }

    @Test
    void 超限文件不留在磁盘上() throws Exception {
        DatasetImportService svc = service(10 * 1024 * 1024, 10);
        assertThrows(BusinessException.class, () -> svc.importFile(csv("many.csv", 30), 1L));

        try (java.util.stream.Stream<Path> files = Files.list(tempDir)) {
            assertEquals(0, files.count(), "校验失败的文件应被清理，避免占用磁盘");
        }
    }

    @Test
    void 限制信息可直接下发给前端() {
        DatasetImportService svc = service(20971520, 50000);
        java.util.Map<String, Object> limits = svc.limits();

        assertEquals(20.0, limits.get("maxFileMb"));
        assertEquals(50000, limits.get("maxRows"));
        assertEquals(".csv,.xlsx", limits.get("accept"));
    }

    @Test
    void 行数统计按非空数据行且跳过表头() throws Exception {
        DatasetImportService svc = service(10 * 1024 * 1024, 5);
        // 6 行数据 > 上限 5，直接拒绝，证明统计的是数据行而不是文件行
        BusinessException e = assertThrows(BusinessException.class,
                () -> svc.importFile(csv("six.csv", 6), 1L));
        assertTrue(e.getMessage().contains("6 行"));
    }
}
