package com.inkforge.topic.service;

import com.inkforge.common.api.BusinessException;
import com.inkforge.common.api.ErrorCode;
import com.inkforge.manuscript.service.ManuscriptService;
import com.inkforge.topic.entity.Topic;
import com.inkforge.topic.repository.TopicRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 选题服务（任务 M2-1，D-1/D-2）：状态标记与采纳创建稿件（双向追溯）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TopicService {

    private final TopicRepository topicRepository;
    private final ManuscriptService manuscriptService;

    /** 选题查询：状态与关键词筛选（D-1） */
    @Transactional(readOnly = true)
    public Page<Topic> list(String status, String keyword, int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        boolean hasStatus = status != null && !status.isBlank();
        boolean hasKeyword = keyword != null && !keyword.isBlank();
        if (hasStatus && hasKeyword) {
            return topicRepository.findByStatusAndNameContainingIgnoreCase(
                    pageable, status, keyword);
        }
        if (hasStatus) {
            return topicRepository.findByStatus(pageable, status);
        }
        if (hasKeyword) {
            return topicRepository.findByNameContainingIgnoreCase(pageable, keyword);
        }
        return topicRepository.findAllByOrderByCreatedAtDesc(pageable);
    }

    /** 手动录入选题（D-1，source=MANUAL） */
    @Transactional
    public Topic create(String name, String targetAudience, String angle,
                        String differentiation) {
        Topic topic = new Topic();
        topic.setName(name);
        topic.setTargetAudience(targetAudience);
        topic.setAngle(angle);
        topic.setDifferentiation(differentiation);
        topic.setSource("MANUAL");
        topic.setStatus(Topic.STATUS_TODO);
        topic.setHotTopicsUsed(false);
        return topicRepository.save(topic);
    }

    /** 状态标记：待写 / 已写 / 放弃（D-1） */
    @Transactional
    public Topic updateStatus(Long id, String status) {
        Topic topic = requireTopic(id);
        if (!List.of(Topic.STATUS_TODO, Topic.STATUS_WRITEN, Topic.STATUS_ABANDONED)
                .contains(status)) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "未知选题状态：" + status);
        }
        topic.setStatus(status);
        return topic;
    }

    /**
     * 采纳创建稿件（D-2 双向追溯）：新稿件 topic_id 回填 + 选题 adopted_manuscript_id
     * 回填且状态 → WRITEN（任务 M2-1 验收：按稿查选题、按选题查稿双向可达）。
     */
    @Transactional
    public Topic adopt(Long id) {
        Topic topic = requireTopic(id);
        if (topic.getAdoptedManuscriptId() != null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "该选题已采纳创建过稿件");
        }
        Long manuscriptId = manuscriptService.create(id).id();
        topic.setAdoptedManuscriptId(manuscriptId);
        topic.setStatus(Topic.STATUS_WRITEN);
        log.info("选题采纳：topic={} → manuscript={}", id, manuscriptId);
        return topic;
    }

    private Topic requireTopic(Long id) {
        return topicRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.TOPIC_NOT_FOUND,
                        "id=" + id));
    }
}