package com.inkforge.publish.repository;

import com.inkforge.publish.entity.PublishData;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * 发布数据仓储（t_publish_data，任务 M6-1）。
 */
public interface PublishDataRepository extends JpaRepository<PublishData, Long> {

    Optional<PublishData> findByManuscriptId(Long manuscriptId);
}