package com.inkforge.memory.longterm;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * 长期记忆仓储（t_long_term_memory，任务 M4-2）。
 */
public interface LongTermMemoryRepository extends JpaRepository<LongTermMemory, Long> {

    List<LongTermMemory> findByEnabledTrueOrderByWeightDesc();

    List<LongTermMemory> findByEnabledTrueAndCategoryOrderByWeightDesc(String category);

    List<LongTermMemory> findByCategory(String category);
}