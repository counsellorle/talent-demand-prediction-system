package com.njivt.talent.report.export;

import com.njivt.talent.report.domain.ReportContent;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.fontbox.ttf.TrueTypeCollection;
import org.apache.pdfbox.pdmodel.font.PDType0Font;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.List;
import java.util.Locale;

/**
 * T-048 / AC-22：PDF 导出（PDFBox + 内嵌中文字体，D-07）。
 * - 字体路径由构造参数/配置提供，支持 TTF/TTC（如 simhei.ttf/msyh.ttc）；
 * - 字体缺失或加载失败时显式抛 ReportExportException，绝不输出乱码 PDF；
 * - 中文通过 PDType0Font 内嵌，PDFTextStripper 可回读。
 */
public class PdfExporter implements ReportExporter {

    private static final String[] DEFAULT_FONT_CANDIDATES = {
            "C:/Windows/Fonts/simhei.ttf",
            "C:/Windows/Fonts/msyh.ttc",
            "C:/Windows/Fonts/simsun.ttc",
            // 部署机宿主字体（compose 把 ${TALENT_HOME}/fonts 挂到 /opt/talent/fonts）
            "/opt/talent/fonts/simhei.ttf",
            // 镜像自带的文泉驿正黑：Alpine 与 Debian 系路径不同，两个都探测
            "/usr/share/fonts/wqy-zenhei/wqy-zenhei.ttc",
            "/usr/share/fonts/truetype/wqy/wqy-zenhei.ttc",
            "/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc"
    };

    private final String fontPath;

    /** 显式字体路径（便于校验与测试）。 */
    public PdfExporter(String fontPath) { this.fontPath = fontPath; }

    /** 默认构造：探测常见中文字体。 */
    public PdfExporter() { this(null); }

    @Override public String format() { return "PDF"; }
    @Override public String extension() { return "pdf"; }

    @Override
    public byte[] export(ReportContent content) {
        if (content == null) throw new ReportExportException("报告内容为空，无法导出 PDF");
        String resolved = resolveFontPath();
        if (resolved == null) {
            throw new ReportExportException("中文字体缺失，无法导出 PDF（请配置 app.report.font-path）");
        }
        PDDocument doc = new PDDocument();
        // .ttc 集合必须活到 doc.save() 之后：PDFBox 的字形子集化延迟到保存时执行，
        // 提前关闭会让嵌入阶段读到已关闭的数据流（现象是 message 为 null 的 NPE）。
        TrueTypeCollection[] ttcHolder = new TrueTypeCollection[1];
        try {
            PDFont font = loadFont(doc, resolved, ttcHolder);
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                float margin = 50;
                float y = PDRectangle.A4.getHeight() - margin;
                float leading = 20;

                y = writeLine(cs, font, 16, margin, y, leading,
                        content.getTitle() == null ? "" : content.getTitle());
                if (content.getPeriod() != null) {
                    y = writeLine(cs, font, 10, margin, y, leading, "报告周期：" + content.getPeriod());
                }
                y -= leading;

                if (content.getSections() != null) {
                    for (ReportContent.Section section : content.getSections()) {
                        if (section == null) continue;
                        if (section.getHeading() != null) {
                            y = writeLine(cs, font, 13, margin, y, leading, section.getHeading());
                        }
                        if (section.getParagraphs() != null) {
                            for (String p : section.getParagraphs()) {
                                y = writeLine(cs, font, 10, margin, y, leading, p == null ? "" : p);
                            }
                        }
                    }
                    y -= leading;
                }

                if (content.getTableHeaders() != null && !content.getTableHeaders().isEmpty()) {
                    y = writeLine(cs, font, 11, margin, y, leading,
                            join(content.getTableHeaders()));
                    if (content.getTableRows() != null) {
                        for (List<String> row : content.getTableRows()) {
                            y = writeLine(cs, font, 10, margin, y, leading, join(row));
                        }
                    }
                }

                if (content.getSourceRefs() != null && !content.getSourceRefs().isEmpty()) {
                    y -= leading;
                    writeLine(cs, font, 9, margin, y, leading,
                            "数据来源：" + String.join("、", content.getSourceRefs()));
                }
            }
            doc.save(out);
            return out.toByteArray();
        } catch (ReportExportException e) {
            throw e;
        } catch (Exception e) {
            throw new ReportExportException("PDF 导出失败: " + e.getMessage(), e);
        } finally {
            try { doc.close(); } catch (Exception ignored) { }
            // 文档关闭后再释放字体集合句柄，避免长期运行累积文件描述符
            if (ttcHolder[0] != null) {
                try { ttcHolder[0].close(); } catch (Exception ignored) { }
            }
        }
    }

    /** 写一行文本；分页由调用方控制（本实现单页，内容超长时逐行下移）。 */
    private float writeLine(PDPageContentStream cs, PDFont font, float size,
                            float x, float y, float leading, String text) throws Exception {
        if (y < 60) return y; // 简化：超出页面底部不再写，避免越界损坏文件
        cs.beginText();
        cs.setFont(font, size);
        cs.newLineAtOffset(x, y);
        cs.showText(text);
        cs.endText();
        return y - leading;
    }

    private String join(List<String> values) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) sb.append("  ");
            sb.append(values.get(i) == null ? "" : values.get(i));
        }
        return sb.toString();
    }

    /**
     * 按扩展名加载字体。.ttc 是「字体集合」（一个文件打包多个字重），
     * PDType0Font.load(doc, File) 内部用 TTFParser 直接解析，遇到集合头会抛异常；
     * 必须先经 TrueTypeCollection 取出具体字体再嵌入。
     * 生产用 simhei.ttf 走第一条快路径，容器内回退的文泉驿正黑是 .ttc，走集合分支。
     */
    private PDFont loadFont(PDDocument doc, String path, TrueTypeCollection[] holder) throws Exception {
        if (!path.toLowerCase(Locale.ROOT).endsWith(".ttc")) {
            return PDType0Font.load(doc, new File(path));
        }
        TrueTypeCollection collection = new TrueTypeCollection(new File(path));
        // 交给调用方统一释放：子集化发生在 doc.save()，此时集合还不能关
        holder[0] = collection;
        final PDFont[] picked = new PDFont[1];
        // 集合里取第一个可用字体即可：本项目只用它排版中文，不区分字重
        collection.processAllFonts(ttf -> {
            if (picked[0] == null) {
                picked[0] = PDType0Font.load(doc, ttf, true);
            }
        });
        if (picked[0] == null) {
            throw new ReportExportException("字体集合中没有可用字体: " + path);
        }
        return picked[0];
    }

    /** 字体解析：显式路径优先，其次探测常见中文字体；均已验证文件存在。 */
    private String resolveFontPath() {
        if (fontPath != null && new File(fontPath).isFile()) return fontPath;
        if (fontPath != null) return null; // 显式指定但无效：显式失败，不回退以免误判
        for (String candidate : DEFAULT_FONT_CANDIDATES) {
            if (new File(candidate).isFile()) return candidate;
        }
        return null;
    }

    /** 供装配层确认字体可用性（启动快速失败）。 */
    public String resolvedFontPathOrNull() { return resolveFontPath(); }
}
