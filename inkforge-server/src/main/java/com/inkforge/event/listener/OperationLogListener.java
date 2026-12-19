package com.inkforge.event.listener;

import com.inkforge.event.ManuscriptStatusChangedEvent;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 业务操作日志监听器（任务 M1-5，NFR-8 可追溯）：
 * 稿件状态流转 → logs/inkforge-biz.log（时间/动作/对象/结果四要素）。
 *
 * <p>观察者语义：与 UiEventBridge（界面）、流水线记录（M4）、记忆沉淀（M6）
 * 互不感知，仅依赖事件本身——新增/删除监听器不影响发布方。
 */
@Slf4j
@Component
public class OperationLogListener {

    private static final Logger BIZ_LOG = LoggerFactory.getLogger("BIZ_LOG");

    @EventListener
    public void onStatusChanged(ManuscriptStatusChangedEvent event) {
        BIZ_LOG.info("状态流转 | 对象=manuscript#{} | 结果={}→{} | 触发={} | 说明={}",
                event.getManuscriptId(),
                event.getFromStatus() == null ? "-" : event.getFromStatus(),
                event.getToStatus(),
                event.getTrigger(),
                event.getPayload().getOrDefault("detail", ""));
    }
}