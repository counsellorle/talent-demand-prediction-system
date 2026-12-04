package com.njivt.talent.collection.adapter;

import com.njivt.talent.collection.domain.CollectedRecord;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;

import java.io.File;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Excel 数据集适配器（M7）：读取 .xlsx/.xls，按表头别名归一化后逐行产出 CollectedRecord。
 * 适用于"采购人提供/公开发布的招聘数据集"通道；不访问网络，故不涉及 robots 约束。
 * 只读打开（readOnly=true）以降低大文件内存占用；行号作为 sourceRef 的一部分，便于回溯到原始行。
 */
public class ExcelDatasetAdapter implements CollectionSourceAdapter {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    @Override
    public String adapter() {
        return CollectionSourceConfig.ADAPTER_EXCEL;
    }

    @Override
    public FetchResult fetch(CollectionSourceConfig config) throws Exception {
        if (config.getPath() == null) {
            throw new IllegalArgumentException("Excel 数据集需要提供 path（服务端可读路径）");
        }
        File file = new File(config.getPath());
        if (!file.isFile()) {
            throw new IllegalArgumentException("数据集文件不存在或不可读: " + config.getPath());
        }

        FetchResult result = new FetchResult();
        result.setSourceRef(file.getName());

        Workbook workbook = null;
        try {
            workbook = WorkbookFactory.create(file, null, true);
            Sheet sheet = config.getSheet() == null
                    ? workbook.getSheetAt(0) : workbook.getSheet(config.getSheet());
            if (sheet == null) {
                throw new IllegalArgumentException("工作表不存在: " + config.getSheet());
            }

            Row headerRow = sheet.getRow(config.getHeaderRow());
            if (headerRow == null) {
                throw new IllegalStateException("表头行为空，无法识别列: row=" + config.getHeaderRow());
            }

            int firstCol = Math.max(0, headerRow.getFirstCellNum());
            int lastCol = headerRow.getLastCellNum();
            List<String> headers = new ArrayList<String>();
            Map<Integer, String> colToHeader = new LinkedHashMap<Integer, String>();
            for (int c = firstCol; c < lastCol; c++) {
                String text = cellText(headerRow.getCell(c), null);
                headers.add(text == null ? "" : text);
                if (text != null && !text.trim().isEmpty()) {
                    colToHeader.put(c, text);
                }
            }

            TabularRecordMapper mapper = new TabularRecordMapper(headers, config.getColumns());
            if (mapper.getFieldToHeader().isEmpty()) {
                throw new IllegalStateException("未能识别任何标准列（企业名称/招聘岗位等），请通过 columns 指定列映射");
            }

            int limit = config.getLimit() <= 0 ? Integer.MAX_VALUE : config.getLimit();
            for (int r = config.getHeaderRow() + 1; r <= sheet.getLastRowNum() && result.getRecords().size() < limit; r++) {
                Row row = sheet.getRow(r);
                if (row == null) {
                    continue;
                }
                Map<String, String> values = new LinkedHashMap<String, String>();
                boolean blank = true;
                for (Map.Entry<Integer, String> e : colToHeader.entrySet()) {
                    Cell cell = row.getCell(e.getKey());
                    String text = cellText(cell, mapper.getFieldToHeader().containsValue(e.getValue())
                            ? fieldOf(mapper, e.getValue()) : null);
                    if (text != null && !text.trim().isEmpty()) {
                        blank = false;
                    }
                    values.put(e.getValue(), text);
                }
                if (blank) {
                    continue;
                }
                result.setRawCount(result.getRawCount() + 1);
                CollectedRecord record = mapper.map(values);
                record.setSourceRef(file.getName() + "#" + (r + 1));
                if (record.isUsable()) {
                    result.add(record);
                } else {
                    result.reject(record.rejectReason());
                    result.warn("第 " + (r + 1) + " 行被拒绝：" + record.rejectReason());
                }
            }
            return result;
        } finally {
            if (workbook != null) {
                try {
                    workbook.close();
                } catch (Exception ignored) {
                    // 只读工作簿关闭失败不影响已读取的数据
                }
            }
        }
    }

    private String fieldOf(TabularRecordMapper mapper, String header) {
        for (Map.Entry<String, String> e : mapper.getFieldToHeader().entrySet()) {
            if (header.equals(e.getValue())) {
                return e.getKey();
            }
        }
        return null;
    }

    /** 单元格转文本：日期按 yyyy-MM-dd，数值去除无意义的尾零，公式取缓存值。 */
    static String cellText(Cell cell, String field) {
        if (cell == null) {
            return null;
        }
        CellType type = cell.getCellType();
        if (type == CellType.FORMULA) {
            type = cell.getCachedFormulaResultType();
        }
        switch (type) {
            case STRING:
                String s = cell.getStringCellValue();
                return s == null ? null : s.trim();
            case BOOLEAN:
                return String.valueOf(cell.getBooleanCellValue());
            case NUMERIC:
                if (DateUtil.isCellDateFormatted(cell)) {
                    LocalDate date = cell.getLocalDateTimeCellValue().toLocalDate();
                    return DAY.format(date);
                }
                double d = cell.getNumericCellValue();
                if (("date".equals(field) || "demandDate".equals(field)) && d > 20000 && d < 80000) {
                    return DAY.format(LocalDate.of(1899, 12, 30).plusDays((long) d));
                }
                return BigDecimal.valueOf(d).stripTrailingZeros().toPlainString();
            default:
                return null;
        }
    }
}
