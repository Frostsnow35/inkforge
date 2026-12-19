package com.inkforge.manuscript.state;

import com.inkforge.common.api.BusinessException;
import com.inkforge.common.api.ErrorCode;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * 稿件状态机（A-6，任务 M1-2；状态模式学习点）。
 *
 * <p>转移表 + 守卫集中于此，杜绝散落在业务代码里的状态 if/else；
 * 所有流转经由 ManuscriptService#transition 单一入口，非法转移集中拒绝。
 * 合法转移全集（设计 5.4，共 7 条运行期转移 + 新建初始态）：
 * <pre>
 * DRAFT → AI_REVIEWING（提交审稿）
 * AI_REVIEWING → TO_REVISE（存在不通过）
 * AI_REVIEWING → FINAL_REVIEW（全部通过）
 * TO_REVISE → AI_REVIEWING（重新提交审稿）
 * FINAL_REVIEW → PUBLISHED（确认发布）
 * FINAL_REVIEW → TO_REVISE（驳回）
 * PUBLISHED → RETROED（复盘完成 / 手动标记，P0 可达性）
 * </pre>
 */
@Component
public class ManuscriptStateMachine {

    private static final Map<ManuscriptStatus, Set<ManuscriptStatus>> TRANSITIONS = Map.of(
            ManuscriptStatus.DRAFT, Set.of(ManuscriptStatus.AI_REVIEWING),
            ManuscriptStatus.AI_REVIEWING, Set.of(
                    ManuscriptStatus.TO_REVISE, ManuscriptStatus.FINAL_REVIEW),
            ManuscriptStatus.TO_REVISE, Set.of(ManuscriptStatus.AI_REVIEWING),
            ManuscriptStatus.FINAL_REVIEW, Set.of(
                    ManuscriptStatus.PUBLISHED, ManuscriptStatus.TO_REVISE),
            ManuscriptStatus.PUBLISHED, Set.of(ManuscriptStatus.RETROED),
            ManuscriptStatus.RETROED, Set.of());

    /** 判定 from → to 是否为合法转移 */
    public boolean canTransition(ManuscriptStatus from, ManuscriptStatus to) {
        return TRANSITIONS.getOrDefault(from, Set.of()).contains(to);
    }

    /** 校验 from → to，非法转移抛 BusinessException（集中拒绝） */
    public void requireTransition(ManuscriptStatus from, ManuscriptStatus to) {
        if (!canTransition(from, to)) {
            throw new BusinessException(ErrorCode.STATUS_TRANSITION_ILLEGAL,
                    from.getLabel() + " → " + to.getLabel());
        }
    }
}