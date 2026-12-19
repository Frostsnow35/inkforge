package com.inkforge.publish.service;

import com.inkforge.common.api.BusinessException;
import com.inkforge.common.api.ErrorCode;
import com.inkforge.publish.entity.PublishData;
import com.inkforge.publish.entity.PublishDataLog;
import com.inkforge.publish.repository.PublishDataLogRepository;
import com.inkforge.publish.repository.PublishDataRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 发布数据服务（任务 M6-1，D-3/D-4）：录入/修改（仅 PUBLISHED 及之后可录入）、
 * 自动逐字段记录修改痕迹（D-4）。
 */
@Service
@RequiredArgsConstructor
public class PublishDataService {

    private final PublishDataRepository dataRepository;
    private final PublishDataLogRepository logRepository;
    private final com.inkforge.manuscript.repository.ManuscriptRepository manuscriptRepository;

    @Transactional(readOnly = true)
    public Optional<PublishData> findByManuscript(Long manuscriptId) {
        return dataRepository.findByManuscriptId(manuscriptId);
    }

    /**
     * 录入/修改（D-3/D-4）：状态守卫（仅 PUBLISHED/RETROED 可录入）+ 逐字段痕迹落库。
     */
    @Transactional
    public PublishData upsert(Long manuscriptId, Instant publishedAt, Integer readCount,
                              Integer likeCount, Integer collectCount, Integer commentCount,
                              Integer followerGain) {
        var manuscript = manuscriptRepository.findById(manuscriptId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MANUSCRIPT_NOT_FOUND,
                        "id=" + manuscriptId));
        String status = manuscript.getStatus().name();
        if (!"PUBLISHED".equals(status) && !"RETROED".equals(status)) {
            throw new BusinessException(ErrorCode.PARAM_INVALID,
                    "仅已发布（PUBLISHED）及复盘（RETROED）状态的稿件可录入发布数据，当前：" + status);
        }

        PublishData data = dataRepository.findByManuscriptId(manuscriptId)
                .orElseGet(() -> {
                    PublishData created = new PublishData();
                    created.setManuscriptId(manuscriptId);
                    created.setPublishedAt(publishedAt == null ? Instant.now() : publishedAt);
                    return created;
                });

        // 先捕获旧值快照（用于痕迹对比），setter 后先 save 主记录拿到 ID，再落痕迹
        Map<String, String> oldValues = Map.of(
                "read_count", String.valueOf(nvl(data.getReadCount())),
                "like_count", String.valueOf(nvl(data.getLikeCount())),
                "collect_count", String.valueOf(nvl(data.getCollectCount())),
                "comment_count", String.valueOf(nvl(data.getCommentCount())),
                "follower_gain", String.valueOf(nvl(data.getFollowerGain())));
        boolean isNew = data.getId() == null;

        data.setReadCount(readCount == null ? nvl(data.getReadCount()) : readCount);
        data.setLikeCount(likeCount == null ? nvl(data.getLikeCount()) : likeCount);
        data.setCollectCount(collectCount == null ? nvl(data.getCollectCount()) : collectCount);
        data.setCommentCount(commentCount == null ? nvl(data.getCommentCount()) : commentCount);
        data.setFollowerGain(followerGain == null ? nvl(data.getFollowerGain()) : followerGain);
        PublishData saved = dataRepository.save(data);

        List<PublishDataLog> logs = new ArrayList<>();
        for (String field : List.of("read_count", "like_count", "collect_count",
                "comment_count", "follower_gain")) {
            String old = oldValues.get(field);
            Integer newVal = switch (field) {
                case "read_count" -> saved.getReadCount();
                case "like_count" -> saved.getLikeCount();
                case "collect_count" -> saved.getCollectCount();
                case "comment_count" -> saved.getCommentCount();
                default -> saved.getFollowerGain();
            };
            if (!old.equals(String.valueOf(nvl(newVal)))) {
                PublishDataLog log = new PublishDataLog();
                log.setPublishDataId(saved.getId());
                log.setFieldName(field);
                log.setOldValue(old);
                log.setNewValue(String.valueOf(nvl(newVal)));
                logs.add(log);
            }
        }
        logs.forEach(logRepository::save);
        return saved;
    }

    private int nvl(Integer value) {
        return value == null ? 0 : value;
    }
}