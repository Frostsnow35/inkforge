package com.inkforge.manuscript.service;

import com.inkforge.common.api.BusinessException;
import com.inkforge.common.api.ErrorCode;
import com.inkforge.event.ManuscriptStatusChangedEvent;
import com.inkforge.topic.repository.TopicRepository;
import com.inkforge.manuscript.dto.ManuscriptDtos;
import com.inkforge.manuscript.entity.Manuscript;
import com.inkforge.manuscript.entity.StatusLog;
import com.inkforge.manuscript.repository.ManuscriptRepository;
import com.inkforge.manuscript.repository.StatusLogRepository;
import com.inkforge.manuscript.state.ManuscriptStateMachine;
import com.inkforge.manuscript.state.ManuscriptStatus;
import com.inkforge.manuscript.state.TransitionTrigger;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import com.inkforge.event.ManuscriptStatusChangedEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 稿件服务（任务 M1-1/M1-2/M1-5）：状态流转的单一入口。
 *
 * <p>所有状态变更必须走 {@link #transition}：状态机校验 → applyStatus →
 * 写 t_status_log → 发布 ManuscriptStatusChangedEvent（A-7）——
 * 订阅方（SSE 界面刷新、操作日志、M4 流水线记录、M6 记忆沉淀）互不感知。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ManuscriptService {

    private final ManuscriptRepository manuscriptRepository;
    private final StatusLogRepository statusLogRepository;
    private final ManuscriptStateMachine stateMachine;
    private final ApplicationEventPublisher eventPublisher;
    private final TopicRepository topicRepository;

    /** 新建稿件（A-1）：初始状态 DRAFT，标题/正文/标签三内容区为空 */
    @Transactional
    public ManuscriptDtos.Detail create(Long topicId) {
        Manuscript manuscript = new Manuscript();
        manuscript.setTitle("");
        manuscript.applyStatus(ManuscriptStatus.DRAFT);
        manuscript.setTopicId(topicId);
        Manuscript saved = manuscriptRepository.save(manuscript);
        // D-2 双向追溯：携带 topicId 建稿时回填选题侧（adopted_manuscript_id + 状态 WRITEN）
        if (topicId != null) {
            topicRepository.findById(topicId).ifPresent(topic -> {
                topic.setAdoptedManuscriptId(saved.getId());
                topic.setStatus(com.inkforge.topic.entity.Topic.STATUS_WRITEN);
                topicRepository.save(topic);
            });
        }
        // 新建即产生一条初始流转记录（from=null → DRAFT）
        statusLogRepository.save(StatusLog.of(
                saved.getId(), null, ManuscriptStatus.DRAFT, TransitionTrigger.USER, "新建稿件"));
        eventPublisher.publishEvent(new ManuscriptStatusChangedEvent(
                this, saved.getId(), null, ManuscriptStatus.DRAFT,
                TransitionTrigger.USER, "新建稿件"));
        return ManuscriptDtos.Detail.from(saved);
    }

    /** 列表 + 状态筛选 + 分页（A-8）；recycled=true 时返回回收站列表 */
    @Transactional(readOnly = true)
    public Page<ManuscriptDtos.ListItem> list(ManuscriptStatus status, boolean recycled,
                                              int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "updatedAt"));
        Page<Manuscript> result = recycled
                ? manuscriptRepository.findByDeletedAtIsNotNull(pageable)
                : (status == null
                        ? manuscriptRepository.findByDeletedAtIsNull(pageable)
                        : manuscriptRepository.findByDeletedAtIsNullAndStatus(pageable, status));
        return result.map(ManuscriptDtos.ListItem::from);
    }

    /** 详情（回收站中的稿件不进入常规详情） */
    @Transactional(readOnly = true)
    public ManuscriptDtos.Detail detail(Long id) {
        return ManuscriptDtos.Detail.from(findActive(id));
    }

    /**
     * 状态流转唯一入口（设计 5.4）：状态机校验 → applyStatus → 写 t_status_log。
     *
     * @param detail  补充说明（如"审稿不通过：2 条规则不通过"），可为空
     */
    @Transactional
    public ManuscriptDtos.Detail transition(Long id, ManuscriptStatus target,
                                            TransitionTrigger trigger, String detail) {
        Manuscript manuscript = findActive(id);
        ManuscriptStatus from = manuscript.getStatus();
        stateMachine.requireTransition(from, target);
        manuscript.applyStatus(target);
        statusLogRepository.save(StatusLog.of(id, from, target, trigger, detail));
        log.info("稿件状态流转：id={} {}→{}（trigger={}）", id, from, target, trigger);
        eventPublisher.publishEvent(new ManuscriptStatusChangedEvent(
                this, id, from, target, trigger, detail));
        return ManuscriptDtos.Detail.from(manuscript);
    }

    /** 提交审稿（A-6）：DRAFT / TO_REVISE → AI_REVIEWING（转移表天然守卫两种来源） */
    @Transactional
    public ManuscriptDtos.Detail submitReview(Long id) {
        return transition(id, ManuscriptStatus.AI_REVIEWING, TransitionTrigger.USER, "提交审稿");
    }

    /** 手动标记已复盘（P0 状态机可达性，设计 5.4）：PUBLISHED → RETROED */
    @Transactional
    public ManuscriptDtos.Detail markRetro(Long id) {
        return transition(id, ManuscriptStatus.RETROED, TransitionTrigger.USER, "手动标记已复盘");
    }

    /** 终审确认发布（B-6 终审操作，任务 M1-12）：FINAL_REVIEW → PUBLISHED */
    @Transactional
    public ManuscriptDtos.Detail confirmFinalReview(Long id) {
        return transition(id, ManuscriptStatus.PUBLISHED, TransitionTrigger.USER, "终审确认发布");
    }

    /** 终审驳回（B-6 终审操作，任务 M1-12）：FINAL_REVIEW → TO_REVISE（审稿意见保留可查看） */
    @Transactional
    public ManuscriptDtos.Detail rejectFinalReview(Long id) {
        return transition(id, ManuscriptStatus.TO_REVISE, TransitionTrigger.USER, "终审驳回");
    }

    /** 按稿件的完整流转历史（t_status_log 倒序） */
    @Transactional(readOnly = true)
    public List<StatusLog> statusHistory(Long id) {
        findActive(id); // 稿件存在性校验
        return statusLogRepository.findByManuscriptIdOrderByCreatedAtDesc(id);
    }

    private Manuscript findActive(Long id) {
        return manuscriptRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.MANUSCRIPT_NOT_FOUND,
                        "id=" + id));
    }
}