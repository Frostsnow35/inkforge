package com.inkforge.manuscript;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.inkforge.common.api.BusinessException;
import com.inkforge.event.ManuscriptStatusChangedEvent;
import com.inkforge.manuscript.dto.ManuscriptDtos;
import com.inkforge.manuscript.service.ManuscriptService;
import com.inkforge.manuscript.state.ManuscriptStatus;
import com.inkforge.manuscript.state.TransitionTrigger;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.event.EventListener;
import org.springframework.transaction.annotation.Transactional;

/**
 * 任务 M1-5 验收（观察者模式闭环）：
 * 状态流转 → 事件发布 → 既有订阅方（UiEventBridge 转发 SSE / OperationLogListener 业务日志）
 * 与新增订阅方（本测试的第三个监听器）全部收到，且发布方代码零改动。
 */
@SpringBootTest(properties = {
        "inkforge.security.key-file=E:/SolidBlade/.inkforge/secret.key"
})
@Transactional
class ManuscriptEventIntegrationTest {

    /** 第三个监听器的计数与最近事件（验证"新增监听器零改动接入"） */
    static final AtomicLong RECEIVED_COUNT = new AtomicLong();
    static volatile ManuscriptStatusChangedEvent lastReceived;

    @Autowired
    private ManuscriptService manuscriptService;

    @BeforeEach
    void resetCounter() {
        RECEIVED_COUNT.set(0);
        lastReceived = null;
    }

    /** 验收：流转后事件到达新增监听器（第三个），字段完整；create（null→DRAFT）同样发布 */
    @Test
    void transitionsPublishEventToNewListener() {
        ManuscriptDtos.Detail created = manuscriptService.create(null);
        manuscriptService.submitReview(created.id());

        assertThat(RECEIVED_COUNT.get()).isEqualTo(2); // create + submitReview
        assertThat(lastReceived).isNotNull();
        assertThat(lastReceived.getManuscriptId()).isEqualTo(created.id());
        assertThat(lastReceived.getFromStatus()).isEqualTo(ManuscriptStatus.DRAFT);
        assertThat(lastReceived.getToStatus()).isEqualTo(ManuscriptStatus.AI_REVIEWING);
        assertThat(lastReceived.getTrigger()).isEqualTo(TransitionTrigger.USER);
        // SSE 帧载荷字段齐全（UiEventBridge 按 payload 转发）
        assertThat(lastReceived.getPayload())
                .containsKeys("manuscriptId", "from", "to", "trigger", "detail");
    }

    /** 验收：非法流转被状态机拒绝，不发布事件（订阅方不误收） */
    @Test
    void illegalTransitionPublishesNothing() {
        ManuscriptDtos.Detail created = manuscriptService.create(null);
        long afterCreate = RECEIVED_COUNT.get();

        assertThatThrownBy(() -> manuscriptService.markRetro(created.id()))
                .isInstanceOf(BusinessException.class);

        assertThat(RECEIVED_COUNT.get()).isEqualTo(afterCreate);
    }

    /** 第三个监听器（M4 流水线记录 / M6 记忆沉淀的占位演示）：新增即生效，发布方零改动 */
    static class ThirdListener {
        @EventListener
        public void onStatusChanged(ManuscriptStatusChangedEvent event) {
            RECEIVED_COUNT.incrementAndGet();
            lastReceived = event;
        }
    }

    @TestConfiguration
    static class ThirdListenerConfig {
        @Bean
        ThirdListener thirdListener() {
            return new ThirdListener();
        }
    }
}