package com.inkforge.event;

import com.inkforge.manuscript.state.ManuscriptStatus;
import com.inkforge.manuscript.state.TransitionTrigger;
import java.util.Map;

/**
 * 稿件状态变更事件（任务 M1-5，A-7）。
 *
 * <p>由 ManuscriptService#transition 发布；订阅方互不感知：
 * UiEventBridge（基类监听，自动转发 SSE 全局总线）、OperationLogListener（本任务）、
 * 流水线记录（M4）、记忆沉淀（M6）均为独立观察者。
 */
public class ManuscriptStatusChangedEvent extends InkForgeEvent {

    public static final String TYPE = "MANUSCRIPT_STATUS_CHANGED";

    private final Long manuscriptId;
    private final ManuscriptStatus fromStatus;
    private final ManuscriptStatus toStatus;
    private final TransitionTrigger trigger;

    public ManuscriptStatusChangedEvent(Object source, Long manuscriptId,
                                        ManuscriptStatus from, ManuscriptStatus to,
                                        TransitionTrigger trigger, String detail) {
        super(source, TYPE, Map.of(
                "manuscriptId", manuscriptId,
                "from", from == null ? "" : from.name(),
                "to", to.name(),
                "trigger", trigger.name(),
                "detail", detail == null ? "" : detail));
        this.manuscriptId = manuscriptId;
        this.fromStatus = from;
        this.toStatus = to;
        this.trigger = trigger;
    }

    public Long getManuscriptId() {
        return manuscriptId;
    }

    public ManuscriptStatus getFromStatus() {
        return fromStatus;
    }

    public ManuscriptStatus getToStatus() {
        return toStatus;
    }

    public TransitionTrigger getTrigger() {
        return trigger;
    }
}