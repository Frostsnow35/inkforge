package com.inkforge.manuscript.repository;

import com.inkforge.manuscript.version.ManuscriptVersion;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;

/**
 * 版本仓储（t_manuscript_version，任务 M1-3/M1-4）。仅插入与查询；级联删除仅限回收站清理。
 */
public interface ManuscriptVersionRepository extends JpaRepository<ManuscriptVersion, Long> {

    /** 最新版本（递增 versionNo 用） */
    Optional<ManuscriptVersion> findFirstByManuscriptIdOrderByVersionNoDesc(Long manuscriptId);

    /** 版本列表（倒序，不含 content 大字段——由实体截取，见 DTO） */
    List<ManuscriptVersion> findByManuscriptIdOrderByVersionNoDesc(Long manuscriptId);

    /** 定位稿件内某版本（回滚/对比用） */
    Optional<ManuscriptVersion> findByIdAndManuscriptId(Long id, Long manuscriptId);

    /** 回收站物理清理时的级联删除（任务 M1-4，需在事务内调用） */
    @Modifying
    void deleteByManuscriptId(Long manuscriptId);
}