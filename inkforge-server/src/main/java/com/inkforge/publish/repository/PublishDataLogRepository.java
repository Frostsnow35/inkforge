package com.inkforge.publish.repository;

import com.inkforge.publish.entity.PublishDataLog;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * 发布数据修改痕迹仓储（t_publish_data_log，任务 M6-1）。
 */
public interface PublishDataLogRepository extends JpaRepository<PublishDataLog, Long> {

    List<PublishDataLog> findByPublishDataIdOrderByChangedAtDesc(Long publishDataId);
}