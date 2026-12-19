package com.inkforge.manuscript.recycle;

import com.inkforge.common.api.BusinessException;
import com.inkforge.common.api.ErrorCode;
import com.inkforge.manuscript.dto.ManuscriptDtos;
import com.inkforge.manuscript.entity.Manuscript;
import com.inkforge.manuscript.repository.ManuscriptRepository;
import java.time.Duration;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 回收站服务（任务 M1-4，A-8）。
 *
 * <p>软删除语义：置 deleted_at 即移入回收站（不流转状态机——回收站不是业务状态，
 * 状态机六态仅描述内容生命周期）；删除不级联物理删除版本/状态日志（恢复即完整）。
 * 保留期 30 天（2026-12-16 拍板），到期由 RecycleCleanerJob 物理清理。
 */
@Service
@RequiredArgsConstructor
public class RecycleService {

    /** 回收站保留天数 */
    public static final int RETENTION_DAYS = 30;

    private final ManuscriptRepository manuscriptRepository;

    /** 移入回收站（A-8）：置 deleted_at，默认列表不可见 */
    @Transactional
    public void moveToRecycleBin(Long id) {
        Manuscript manuscript = findActive(id);
        manuscript.setDeletedAt(Instant.now());
    }

    /** 从回收站恢复（A-8）：置空 deleted_at，回到默认列表 */
    @Transactional
    public void restore(Long id) {
        Manuscript manuscript = manuscriptRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.MANUSCRIPT_NOT_FOUND, "id=" + id));
        if (manuscript.getDeletedAt() == null) {
            throw new BusinessException(ErrorCode.MANUSCRIPT_DELETED, "稿件不在回收站中，无法恢复");
        }
        manuscript.setDeletedAt(null);
    }

    /** 回收站列表（A-8）：每条展示剩余保留天数（30 − 已删天数，最低 0） */
    @Transactional(readOnly = true)
    public Page<ManuscriptDtos.ListItem> recycleList(int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "deletedAt"));
        return manuscriptRepository.findByDeletedAtIsNotNull(pageable)
                .map(m -> ManuscriptDtos.ListItem.recycleItem(m, remainingDays(m)));
    }

    /** 剩余保留天数 = 30 − 已删天数（向下取整，最低 0） */
    public static long remainingDays(Manuscript manuscript) {
        long deletedDays = Duration.between(manuscript.getDeletedAt(), Instant.now()).toDays();
        return Math.max(0, RETENTION_DAYS - deletedDays);
    }

    private Manuscript findActive(Long id) {
        return manuscriptRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.MANUSCRIPT_NOT_FOUND, "id=" + id));
    }
}