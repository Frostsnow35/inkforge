package com.inkforge.memory.longterm;

import com.inkforge.memory.session.AgentMessage;
import com.inkforge.memory.session.AgentMessageRepository;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * 自动偏好学习（「墨坊学你」）：
 * 从用户的改稿指令中提炼「喜欢 / 不喜欢」，去重后写入长期记忆。
 * 规则提炼、零额外模型调用；改稿时自动触发，也可手动扫描历史指令。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PreferenceLearningService {

    private final LongTermMemoryService memoryService;
    private final LongTermMemoryRepository memoryRepository;
    private final AgentMessageRepository messageRepository;

    /** 否定表达：不喜欢/反感 */
    private static final Pattern NEGATIVE = Pattern.compile(
            "(?:不要|别|避免|不喜欢|讨厌|去掉|删掉|删除|少用|别用|不想)\\s*"
                    + "([^，。；,;\\n]{2,30})");
    /** 肯定表达：喜欢/偏好 */
    private static final Pattern POSITIVE = Pattern.compile(
            "(?:多用|喜欢|偏爱|偏好|保持|希望|要更|尽量)\\s*"
                    + "([^，。；,;\\n]{2,30})");

    public record MemoryDraft(String category, String content) {
    }

    public record LearnResult(int learned, List<String> items) {
    }

    /** 单条指令学习（改稿时自动调用） */
    public LearnResult learnFromInstruction(String instruction, String sourceRef) {
        if (instruction == null || instruction.isBlank()) {
            return new LearnResult(0, List.of());
        }
        return persist(extract(instruction), sourceRef, 3);
    }

    /** 扫描历史用户指令（手动「了解我」） */
    public LearnResult scanRecentInstructions(int limit) {
        List<AgentMessage> messages = messageRepository.findTop200ByRoleOrderByIdDesc("USER");
        List<MemoryDraft> drafts = new ArrayList<>();
        int scanned = 0;
        for (AgentMessage message : messages) {
            if (scanned >= Math.max(1, limit)) {
                break;
            }
            drafts.addAll(extract(message.getContent()));
            scanned++;
        }
        return persist(drafts, "auto-scan", 8);
    }

    private List<MemoryDraft> extract(String text) {
        Set<MemoryDraft> drafts = new LinkedHashSet<>();
        Matcher negative = NEGATIVE.matcher(text);
        while (negative.find()) {
            String phrase = clean(negative.group(1));
            if (phrase.length() >= 2) {
                drafts.add(new MemoryDraft(
                        LongTermMemory.CATEGORY_AVERSION, "不喜欢" + phrase));
            }
        }
        Matcher positive = POSITIVE.matcher(text);
        while (positive.find()) {
            String phrase = clean(positive.group(1));
            if (phrase.length() >= 2) {
                drafts.add(new MemoryDraft(
                        LongTermMemory.CATEGORY_PREFERENCE, "偏好" + phrase));
            }
        }
        return new ArrayList<>(drafts);
    }

    private String clean(String phrase) {
        return phrase.trim()
                .replaceFirst("^(使用|用|出现|再)+", "")
                .trim();
    }

    private LearnResult persist(List<MemoryDraft> drafts, String sourceRef, int max) {
        List<String> saved = new ArrayList<>();
        int learned = 0;
        for (MemoryDraft draft : drafts) {
            if (learned >= max) {
                break;
            }
            if (draft.content().length() < 3 || exists(draft.content())) {
                continue;
            }
            memoryService.saveMemory(draft.category(), draft.content(), "AGENT", sourceRef);
            saved.add(draft.content());
            learned++;
        }
        log.info("自动偏好学习：新增 {} 条（sourceRef={}）", learned, sourceRef);
        return new LearnResult(learned, saved);
    }

    private boolean exists(String content) {
        String normalized = content.replaceAll("\\s+", "");
        return memoryRepository.findByEnabledTrueOrderByWeightDesc().stream()
                .map(m -> m.getContent() == null ? ""
                        : m.getContent().replaceAll("\\s+", ""))
                .anyMatch(existing -> existing.equals(normalized)
                        || (existing.length() >= 6 && existing.contains(normalized))
                        || (normalized.length() >= 6 && normalized.contains(existing)));
    }
}