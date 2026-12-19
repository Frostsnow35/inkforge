package com.inkforge.manuscript.dto;

import com.inkforge.manuscript.entity.Manuscript;
import com.inkforge.manuscript.state.ManuscriptStatus;
import java.time.Instant;
import java.util.List;

/**
 * 稿件域 DTO 集合（任务 M1-1，设计 4.2 稿件工作台）。
 */
public final class ManuscriptDtos {

    private ManuscriptDtos() {
    }

    /** 新建稿件请求（A-1）：可带 topicId（D-2 采纳创建） */
    public record CreateRequest(Long topicId) {
    }

    /** 列表项（A-8）：标题/状态/最近更新时间；回收站列表时 daysLeft 非空（剩余保留天数，任务 M1-4） */
    public record ListItem(
            Long id,
            String title,
            ManuscriptStatus status,
            Instant updatedAt,
            Long daysLeft) {

        public static ListItem from(Manuscript m) {
            return new ListItem(m.getId(), m.getTitle(), m.getStatus(), m.getUpdatedAt(), null);
        }

        /** 回收站列表项（含剩余保留天数） */
        public static ListItem recycleItem(Manuscript m, long daysLeft) {
            return new ListItem(m.getId(), m.getTitle(), m.getStatus(), m.getUpdatedAt(), daysLeft);
        }
    }

    /** 详情：三内容区 + 状态 + 乐观锁基线（M1-3 自动保存使用 contentUpdatedAt） */
    public record Detail(
            Long id,
            String title,
            String content,
            List<String> tags,
            ManuscriptStatus status,
            Long currentVersionId,
            Long topicId,
            boolean styleEnabled,
            Instant contentUpdatedAt,
            Instant createdAt,
            Instant updatedAt) {

        public static Detail from(Manuscript m) {
            return new Detail(m.getId(), m.getTitle(), m.getContent(),
                    m.getTags() == null ? List.of() : m.getTags(),
                    m.getStatus(), m.getCurrentVersionId(), m.getTopicId(),
                    m.isStyleEnabled(), m.getContentUpdatedAt(), m.getCreatedAt(), m.getUpdatedAt());
        }
    }

    /** 编辑保存请求（A-2/A-3）：baseUpdatedAt 为乐观锁基线（contentUpdatedAt） */
    public record SaveContentRequest(
            String title,
            String content,
            List<String> tags,
            Instant baseUpdatedAt) {
    }

    /** 编辑保存响应：新的乐观锁基线 */
    public record SaveContentResponse(Instant contentUpdatedAt) {
    }

    /** 版本列表项（A-4/B-11）：不含正文大字段 */
    public record VersionInfo(
            Long id,
            int versionNo,
            String title,
            String source,
            String remark,
            Instant createdAt) {

        public static VersionInfo from(com.inkforge.manuscript.version.ManuscriptVersion v) {
            return new VersionInfo(v.getId(), v.getVersionNo(), v.getTitle(),
                    v.getSource(), v.getRemark(), v.getCreatedAt());
        }
    }

    /** 版本对比结果（B-11 简化实现）：段落级操作序列 */
    public record DiffResponse(
            Long versionId,
            Long againstId,
            List<com.inkforge.manuscript.version.DiffAssembler.DiffOp> ops) {
    }
}