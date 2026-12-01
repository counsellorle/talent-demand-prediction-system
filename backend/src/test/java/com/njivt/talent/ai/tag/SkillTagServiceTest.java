package com.njivt.talent.ai.tag;

import com.njivt.talent.ai.tag.domain.SkillTag;
import com.njivt.talent.ai.tag.domain.TagStatus;
import com.njivt.talent.ai.tag.repository.InMemorySkillTagRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * T-027 验证：标签新增/维护/校正（AC-09），无对应标签标记待确认不自动归并（AC-10）。
 */
class SkillTagServiceTest {

    private SkillTagService service;

    @BeforeEach
    void setup() {
        service = new SkillTagService(new InMemorySkillTagRepository());
    }

    private SkillTag newTag(String name, String type) {
        return new SkillTag(null, name, type, 1L, "岗位描述原文", 0.9,
                "公开招聘平台", "2026-12-01 10:00:00", "https://job.example.com/1");
    }

    @Test
    void ac09_createAndMaintainTag() {
        SkillTag created = service.create(newTag("Java", "SKILL"));
        assertNotNull(created.getId());
        assertEquals(TagStatus.PENDING, created.getStatus());

        SkillTag confirmed = service.updateStatus(created.getId(), TagStatus.CONFIRMED, 1001L);
        assertEquals(TagStatus.CONFIRMED, confirmed.getStatus());
        assertEquals(1001L, confirmed.getCorrectedBy().longValue());
    }

    @Test
    void ac09_correctTag() {
        SkillTag created = service.create(newTag("Java", "SKILL"));
        SkillTag corrected = service.updateName(created.getId(), "Java 8", 1001L);
        assertEquals("Java 8", corrected.getTagName());
        assertEquals(TagStatus.CORRECTED, corrected.getStatus());
    }

    @Test
    void ac10_unmatchedTagMarkedPending_notAutoMerged() {
        SkillTag created = service.create(newTag("未知框架XYZ", "SKILL"));
        assertEquals(TagStatus.PENDING, created.getStatus(), "无对应标签须标记待确认");
        List<SkillTag> pending = service.listByStatus(TagStatus.PENDING);
        assertEquals(1, pending.size());
        assertEquals("未知框架XYZ", pending.get(0).getTagName(), "不得自动归并到其他标签");
    }

    @Test
    void listAll_returnsAll() {
        service.create(newTag("Java", "SKILL"));
        service.create(newTag("Spring Boot", "TOOL"));
        assertEquals(2, service.listAll().size());
    }

    @Test
    void updateMissingTag_throwsExplicit() {
        assertThrows(Exception.class, () -> service.updateStatus(999L, TagStatus.CONFIRMED, 1001L));
    }
}
