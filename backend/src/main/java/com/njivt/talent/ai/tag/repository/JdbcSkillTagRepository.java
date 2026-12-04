package com.njivt.talent.ai.tag.repository;

import com.njivt.talent.ai.tag.domain.SkillTag;
import com.njivt.talent.ai.tag.domain.TagStatus;
import com.njivt.talent.common.persistence.JdbcSupport;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.util.List;
import java.util.Optional;

/**
 * 技能标签 JDBC 仓储（M7+ / REQ-06，AC-09/10）。
 * 此前只有内存实现：重启后标签全空，知识点映射永远判为 UNMAPPED。落库后标签可跨重启留存。
 * V3 skill_tag 的溯源三字段为 NOT NULL（INV-01），写入时必须带来源渠道/时间/出处。
 */
public class JdbcSkillTagRepository extends JdbcSupport implements SkillTagRepository {

    private final RowMapper<SkillTag> mapper = (rs, rowNum) -> new SkillTag(
            rs.getLong("id"),
            rs.getString("tag_name"),
            rs.getString("tag_type"),
            rs.getObject("source_position_id") == null ? null : rs.getLong("source_position_id"),
            rs.getString("raw_text"),
            rs.getObject("confidence") == null ? null : rs.getDouble("confidence"),
            rs.getString("source_channel"),
            rs.getString("collected_at"),
            rs.getString("source_ref"),
            TagStatus.valueOf(rs.getString("status")),
            rs.getObject("corrected_by") == null ? null : rs.getLong("corrected_by"));

    public JdbcSkillTagRepository(JdbcTemplate jdbc) {
        super(jdbc);
    }

    @Override
    public SkillTag save(SkillTag tag) {
        if (tag.getId() == null) {
            long id = insert("INSERT INTO skill_tag(tag_name, tag_type, source_position_id, raw_text, confidence,"
                            + " status, corrected_by, source_channel, collected_at, source_ref)"
                            + " VALUES(?,?,?,?,?,?,?,?,?,?)",
                    tag.getTagName(), tag.getTagType(), tag.getSourcePositionId(), tag.getRawText(),
                    tag.getConfidence(), tag.getStatus().name(), tag.getCorrectedBy(),
                    tag.getSourceChannel(), timestamp(tag.getCollectedAt()), tag.getSourceRef());
            return tag.withId(id);
        }
        update("UPDATE skill_tag SET tag_name = ?, tag_type = ?, raw_text = ?, confidence = ?, status = ?,"
                        + " corrected_by = ? WHERE id = ?",
                tag.getTagName(), tag.getTagType(), tag.getRawText(), tag.getConfidence(),
                tag.getStatus().name(), tag.getCorrectedBy(), tag.getId());
        return tag;
    }

    @Override
    public Optional<SkillTag> findById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        List<SkillTag> list = jdbc.query("SELECT * FROM skill_tag WHERE id = ?", mapper, id);
        return list.isEmpty() ? Optional.empty() : Optional.of(list.get(0));
    }

    @Override
    public List<SkillTag> findAll() {
        return jdbc.query("SELECT * FROM skill_tag ORDER BY id", mapper);
    }

    @Override
    public List<SkillTag> findByStatus(TagStatus status) {
        return jdbc.query("SELECT * FROM skill_tag WHERE status = ? ORDER BY id", mapper, status.name());
    }

    /**
     * 领域对象用字符串承载采集时间；无法解析时用当前时间兜底而不是写 null，
     * 因为列定义为 NOT NULL（INV-01 要求可追溯）。
     */
    private static java.sql.Timestamp timestamp(String value) {
        if (value == null || value.trim().isEmpty()) {
            return new java.sql.Timestamp(System.currentTimeMillis());
        }
        String text = value.trim().replace('T', ' ');
        if (text.length() == 10) {
            text = text + " 00:00:00";
        }
        try {
            return java.sql.Timestamp.valueOf(text);
        } catch (IllegalArgumentException e) {
            return new java.sql.Timestamp(System.currentTimeMillis());
        }
    }
}
