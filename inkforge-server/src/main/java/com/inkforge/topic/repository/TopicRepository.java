package com.inkforge.topic.repository;

import com.inkforge.topic.entity.Topic;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * 选题仓储（t_topic，任务 M2-1）。
 */
public interface TopicRepository extends JpaRepository<Topic, Long> {

    Page<Topic> findByStatus(Pageable pageable, String status);

    Page<Topic> findAllByOrderByCreatedAtDesc(Pageable pageable);

    Page<Topic> findByStatusAndNameContainingIgnoreCase(
            Pageable pageable, String status, String keyword);

    Page<Topic> findByNameContainingIgnoreCase(Pageable pageable, String keyword);

    List<Topic> findBySourceRunIdOrderByIdAsc(Long sourceRunId);

    List<Topic> findByIdIn(List<Long> ids);
}