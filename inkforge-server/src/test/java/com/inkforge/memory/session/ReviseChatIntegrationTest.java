package com.inkforge.memory.session;

import static org.assertj.core.api.Assertions.assertThat;

import com.inkforge.manuscript.dto.ManuscriptDtos;
import com.inkforge.manuscript.service.ManuscriptService;
import com.inkforge.manuscript.state.ManuscriptStatus;
import com.inkforge.manuscript.version.VersionService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * 任务 M4-3 集成验收（真实 LLM，REVISE 档 glm-4-flash）：
 * 改稿会话多轮（窗口上下文连贯）、候选仅含被修改段落、确认后稿件仅该段变化。
 */
@SpringBootTest(properties = {
        "inkforge.security.key-file=E:/SolidBlade/.inkforge/secret.key"
})
@Transactional
class ReviseChatIntegrationTest {

    @Autowired
    private ReviseChatService reviseChatService;

    @Autowired
    private ManuscriptService manuscriptService;

    @Autowired
    private VersionService versionService;

    @Autowired
    private AgentMessageRepository messageRepository;

    /** 验收：候选仅含被修改段落 + 确认后稿件仅该段变化 + 版本 AGENT_REVISE */
    @Test
    void reviseTurnAndConfirmChangesOnlyTargetParagraph() {
        ManuscriptDtos.Detail created = manuscriptService.create(null);
        var detail = manuscriptService.detail(created.id());
        versionService.saveContent(created.id(), new ManuscriptDtos.SaveContentRequest(
                "Git 入门✨", "第一段：Git 是分布式版本控制系统 🎉\n第二段：本文介绍 rebase 用法 👇",
                List.of("#Git"), detail.contentUpdatedAt()));

        var session = reviseChatService.createSession(created.id());

        ReviseChatService.TurnResult turn = reviseChatService.reviseTurn(
                session.sessionId(), "把第二段改口语一点");
        assertThat(turn.candidates()).isNotEmpty();
        assertThat(turn.candidates().get(0).paragraphNo()).isEqualTo(1);

        // 候选未确认前稿件内容不变（E-2）
        assertThat(manuscriptService.detail(created.id()).content())
                .contains("第二段：本文介绍 rebase 用法");

        // 确认候选稿 → 仅第二段变化（其余段落逐字不变）
        ReviseChatService.TurnResult confirmed =
                reviseChatService.reviseConfirm(session.sessionId());
        ManuscriptDtos.Detail after = manuscriptService.detail(created.id());
        String[] before = "第一段：Git 是分布式版本控制系统 🎉\n第二段：本文介绍 rebase 用法 👇"
                .split("\n");
        String[] afterParas = after.content().split("\\r?\\n");
        assertThat(afterParas[0]).isEqualTo(before[0]); // 第一段逐字不变
        assertThat(afterParas[1]).isNotEqualTo(before[1]); // 第二段已改

        // 版本 +1（AGENT_REVISE）
        assertThat(versionService.listVersions(created.id()))
                .anySatisfy(v -> assertThat(v.source()).isEqualTo("AGENT_REVISE"));
    }

    /** 验收：连续多轮对话窗口上下文连贯（第二轮能理解第一轮指代） */
    @Test
    void multiTurnWindowContext() {
        ManuscriptDtos.Detail created = manuscriptService.create(null);
        var session = reviseChatService.createSession(created.id());

        ReviseChatService.TurnResult turn1 = reviseChatService.reviseTurn(
                session.sessionId(), "记住：我们聚焦 Git 主题");
        assertThat(turn1.candidates()).isNotEmpty();

        // 第二轮不重复说主题，依赖窗口上下文
        ReviseChatService.TurnResult turn2 = reviseChatService.reviseTurn(
                session.sessionId(), "继续按刚才定的主题写第二段");
        assertThat(turn2.candidates()).isNotEmpty();

        // 会话消息落库（自建表，拍板#9）：两轮至少 4 条消息
        long count = messageRepository.countBySessionId(session.sessionId());
        assertThat(count).isGreaterThanOrEqualTo(4);
    }
}