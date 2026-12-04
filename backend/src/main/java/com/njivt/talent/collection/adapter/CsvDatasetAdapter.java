package com.njivt.talent.collection.adapter;

import com.njivt.talent.collection.domain.CollectedRecord;

import java.io.BufferedReader;
import java.io.File;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * CSV/TSV 数据集适配器（M7）。
 * 特点：流式按行读取，不把整表载入内存；支持引号包裹、双引号转义与 UTF-8 BOM。
 */
public class CsvDatasetAdapter implements CollectionSourceAdapter {

    @Override
    public String adapter() {
        return CollectionSourceConfig.ADAPTER_CSV;
    }

    @Override
    public FetchResult fetch(CollectionSourceConfig config) throws Exception {
        if (config.getPath() == null) {
            throw new IllegalArgumentException("CSV 数据集需要提供 path");
        }
        File file = new File(config.getPath());
        if (!file.isFile()) {
            throw new IllegalArgumentException("数据集文件不存在或不可读: " + config.getPath());
        }
        char delimiter = config.getPath().toLowerCase().endsWith(".tsv") ? '\t' : ',';
        Charset charset = Charset.forName(config.getEncoding() == null ? "UTF-8" : config.getEncoding());

        FetchResult result = new FetchResult();
        result.setSourceRef(file.getName());

        BufferedReader reader = Files.newBufferedReader(file.toPath(), charset);
        try {
            List<String> headers = null;
            TabularRecordMapper mapper = null;
            String line;
            int lineNo = 0;
            int limit = config.getLimit() <= 0 ? Integer.MAX_VALUE : config.getLimit();
            while ((line = reader.readLine()) != null) {
                lineNo++;
                if (lineNo == 1 && !line.isEmpty() && line.charAt(0) == '\uFEFF') {
                    line = line.substring(1);
                }
                if (lineNo - 1 < config.getHeaderRow()) {
                    continue;
                }
                List<String> cells = parseLine(line, delimiter);
                if (headers == null) {
                    headers = cells;
                    mapper = new TabularRecordMapper(headers, config.getColumns());
                    if (mapper.getFieldToHeader().isEmpty()) {
                        throw new IllegalStateException("未能识别任何标准列，请通过 columns 指定列映射");
                    }
                    continue;
                }
                if (cells.size() == 1 && cells.get(0).trim().isEmpty()) {
                    continue;
                }
                Map<String, String> row = new LinkedHashMap<String, String>();
                for (int i = 0; i < headers.size() && i < cells.size(); i++) {
                    row.put(headers.get(i), cells.get(i));
                }
                result.setRawCount(result.getRawCount() + 1);
                CollectedRecord record = mapper.map(row);
                record.setSourceRef(file.getName() + "#" + lineNo);
                if (record.isUsable()) {
                    result.add(record);
                } else {
                    result.reject(record.rejectReason());
                    result.warn("第 " + lineNo + " 行被拒绝：" + record.rejectReason());
                }
                if (result.getRecords().size() >= limit) {
                    break;
                }
            }
            if (mapper == null) {
                throw new IllegalStateException("CSV 为空或无表头行");
            }
            return result;
        } finally {
            reader.close();
        }
    }

    /** 最小 CSV 解析：逗号（或制表符）分隔、双引号包裹、"" 转义。 */
    static List<String> parseLine(String line, char delimiter) {
        List<String> out = new ArrayList<String>();
        StringBuilder sb = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
                        sb.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    sb.append(c);
                }
            } else if (c == '"') {
                inQuotes = true;
            } else if (c == delimiter) {
                out.add(sb.toString());
                sb.setLength(0);
            } else {
                sb.append(c);
            }
        }
        out.add(sb.toString());
        return out;
    }
}
