package com.inkforge.manuscript.version;

import com.inkforge.common.api.BusinessException;
import com.inkforge.common.api.ErrorCode;
import com.inkforge.manuscript.dto.ManuscriptDtos;
import com.inkforge.manuscript.entity.Manuscript;
import com.inkforge.manuscript.repository.ManuscriptRepository;
import com.inkforge.manuscript.repository.ManuscriptVersionRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 版本与保存服务（任务 M1-3）。
 *
 * <ul>
 *   <li>自动保存（A-3）：直接更新 content 列，不产生版本；baseUpdatedAt 乐观锁，
 *       过期抛 {@link SaveConflictException}（HTTP 409）；</li>
 *   <li>手动保存版本（A-4）：source=MANUAL，versionNo 递增；</li>
 *   <li>回滚（A-5）：读旧版本 → 写稿件 → 追加新版本 source=ROLLBACK
 *       且 remark="回滚自版本N"，不覆盖历史。</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class VersionService {

    private final ManuscriptRepository manuscriptRepository;
    private final ManuscriptVersionRepository versionRepository;

    /**
     * 自动保存（A-3）：乐观锁比对 + 直接更新内容列；不产生版本。
     * 时间戳统一截断到秒（MySQL DATETIME 精度），保证"响应值 = 内存值 = 库值"三方一致，
     * 否则纳秒残留会导致下次保存必然误报冲突。
     */
    @Transactional
    public ManuscriptDtos.SaveContentResponse saveContent(
            Long id, ManuscriptDtos.SaveContentRequest request) {
        Manuscript manuscript = findActive(id);
        if (!manuscript.getContentUpdatedAt().equals(request.baseUpdatedAt())) {
            throw new SaveConflictException(
                    "内容已被其他会话修改（baseUpdatedAt 过期），请刷新后重试");
        }
        manuscript.setTitle(request.title());
        manuscript.setContent(request.content());
        manuscript.setTags(request.tags());
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        manuscript.setContentUpdatedAt(now);
        return new ManuscriptDtos.SaveContentResponse(now);
    }

    /** 手动保存版本（A-4）：快照稿件当前内容，source=MANUAL；空稿件以空串快照（content 非空约束） */
    @Transactional
    public ManuscriptDtos.VersionInfo saveVersion(Long id, String remark) {
        return saveVersion(id, ManuscriptVersion.SOURCE_MANUAL, remark);
    }

    /** 指定来源保存版本（任务 M1-8：WriterAgent 用 AI_GENERATE） */
    @Transactional
    public ManuscriptDtos.VersionInfo saveVersion(Long id, String source, String remark) {
        Manuscript manuscript = findActive(id);
        int nextNo = nextVersionNo(id);
        ManuscriptVersion version = versionRepository.save(ManuscriptVersion.builder()
                .manuscriptId(id)
                .versionNo(nextNo)
                .title(manuscript.getTitle())
                .content(manuscript.getContent() == null ? "" : manuscript.getContent())
                .tags(manuscript.getTags())
                .source(source)
                .remark(remark)
                .build());
        manuscript.setCurrentVersionId(version.getId());
        return ManuscriptDtos.VersionInfo.from(version);
    }

    /** 版本列表（A-4/B-11）：含来源标记与时间，不含正文大字段 */
    @Transactional(readOnly = true)
    public List<ManuscriptDtos.VersionInfo> listVersions(Long id) {
        findActive(id);
        return versionRepository.findByManuscriptIdOrderByVersionNoDesc(id)
                .stream().map(ManuscriptDtos.VersionInfo::from).toList();
    }

    /** 回滚（A-5）：当前内容 ← 旧版本，追加新版本 source=ROLLBACK（不覆盖历史） */
    @Transactional
    public ManuscriptDtos.VersionInfo rollback(Long id, Long versionId) {
        Manuscript manuscript = findActive(id);
        ManuscriptVersion source = versionRepository.findByIdAndManuscriptId(versionId, id)
                .orElseThrow(() -> new BusinessException(ErrorCode.VERSION_NOT_FOUND,
                        "id=" + versionId));

        manuscript.setTitle(source.getTitle());
        manuscript.setContent(source.getContent());
        manuscript.setTags(source.getTags());

        int nextNo = nextVersionNo(id);
        ManuscriptVersion rolled = versionRepository.save(ManuscriptVersion.builder()
                .manuscriptId(id)
                .versionNo(nextNo)
                .title(source.getTitle())
                .content(source.getContent())
                .tags(source.getTags())
                .source(ManuscriptVersion.SOURCE_ROLLBACK)
                .remark("回滚自版本" + source.getVersionNo())
                .build());
        manuscript.setCurrentVersionId(rolled.getId());
        return ManuscriptDtos.VersionInfo.from(rolled);
    }

    /** 版本对比（B-11 简化实现）：对指定版本与其基准版本做段落级 diff */
    @Transactional(readOnly = true)
    public ManuscriptDtos.DiffResponse diff(Long id, Long versionId, Long againstId) {
        findActive(id);
        ManuscriptVersion target = requireVersion(id, versionId);
        ManuscriptVersion against = requireVersion(id, againstId);
        return new ManuscriptDtos.DiffResponse(
                target.getId(), against.getId(),
                DiffAssembler.diff(against.getContent(), target.getContent()));
    }

    private ManuscriptVersion requireVersion(Long manuscriptId, Long versionId) {
        return versionRepository.findByIdAndManuscriptId(versionId, manuscriptId)
                .orElseThrow(() -> new BusinessException(ErrorCode.VERSION_NOT_FOUND,
                        "id=" + versionId));
    }

    private int nextVersionNo(Long id) {
        return versionRepository.findFirstByManuscriptIdOrderByVersionNoDesc(id)
                .map(ManuscriptVersion::getVersionNo).orElse(0) + 1;
    }

    private Manuscript findActive(Long id) {
        return manuscriptRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.MANUSCRIPT_NOT_FOUND,
                        "id=" + id));
    }
}