package com.njivt.talent.ai.prompts;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.util.StreamUtils;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 基于 classpath 文件的 Prompt 模板仓储（M0 骨架实现）。
 * 模板放 src/main/resources/prompts/{name}.v{version}.txt；未来切库仓储只需替换实现。
 */
@Component
public class ClasspathPromptRepository implements PromptRepository {

    private static final Pattern VAR = Pattern.compile("\\$\\{([^}]+)}");

    /** 默认模板版本（version=null 即取当前版本，与模板文件 *.v1.txt 命名一致）。 */
    private static final String DEFAULT_VERSION = "1";

    @Override
    public String get(String name, String version) {
        String effective = (version == null || version.trim().isEmpty()) ? DEFAULT_VERSION : version;
        String path = "prompts/" + name + ".v" + effective + ".txt";
        ClassPathResource res = new ClassPathResource(path);
        if (!res.exists()) {
            throw new PromptNotFoundException("Prompt 模板不存在: " + path);
        }
        try (InputStream in = res.getInputStream()) {
            return StreamUtils.copyToString(in, StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new PromptNotFoundException("Prompt 模板读取失败: " + path, e);
        }
    }

    @Override
    public String render(String name, String version, Map<String, Object> variables) {
        String tpl = get(name, version);
        Matcher m = VAR.matcher(tpl);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            Object v = variables == null ? null : variables.get(m.group(1));
            m.appendReplacement(sb, Matcher.quoteReplacement(v == null ? "" : String.valueOf(v)));
        }
        m.appendTail(sb);
        return sb.toString();
    }
}
