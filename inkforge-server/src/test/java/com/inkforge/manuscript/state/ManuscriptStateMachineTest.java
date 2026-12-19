package com.inkforge.manuscript.state;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.inkforge.common.api.BusinessException;
import com.inkforge.common.api.ErrorCode;
import org.junit.jupiter.api.Test;

/**
 * 任务 M1-2 验收：状态机转移表全集（7 条合法转移）+ 非法转移集中拒绝。
 */
class ManuscriptStateMachineTest {

    private final ManuscriptStateMachine machine = new ManuscriptStateMachine();

    /** 7 条合法转移（设计 5.4 全集）逐一验证 */
    @Test
    void allLegalTransitionsAllowed() {
        assertTrue(machine.canTransition(ManuscriptStatus.DRAFT, ManuscriptStatus.AI_REVIEWING));
        assertTrue(machine.canTransition(
                ManuscriptStatus.AI_REVIEWING, ManuscriptStatus.TO_REVISE));
        assertTrue(machine.canTransition(
                ManuscriptStatus.AI_REVIEWING, ManuscriptStatus.FINAL_REVIEW));
        assertTrue(machine.canTransition(
                ManuscriptStatus.TO_REVISE, ManuscriptStatus.AI_REVIEWING));
        assertTrue(machine.canTransition(
                ManuscriptStatus.FINAL_REVIEW, ManuscriptStatus.PUBLISHED));
        assertTrue(machine.canTransition(
                ManuscriptStatus.FINAL_REVIEW, ManuscriptStatus.TO_REVISE));
        assertTrue(machine.canTransition(ManuscriptStatus.PUBLISHED, ManuscriptStatus.RETROED));
    }

    /** 代表性非法转移（跳阶段、回退、终态出边）全部拒绝 */
    @Test
    void illegalTransitionsRejected() {
        // 跳阶段
        assertFalse(machine.canTransition(ManuscriptStatus.DRAFT, ManuscriptStatus.PUBLISHED));
        assertFalse(machine.canTransition(ManuscriptStatus.DRAFT, ManuscriptStatus.TO_REVISE));
        assertFalse(machine.canTransition(
                ManuscriptStatus.AI_REVIEWING, ManuscriptStatus.PUBLISHED));
        // 回退
        assertFalse(machine.canTransition(ManuscriptStatus.TO_REVISE, ManuscriptStatus.DRAFT));
        assertFalse(machine.canTransition(ManuscriptStatus.PUBLISHED, ManuscriptStatus.DRAFT));
        // 终态无出边
        assertFalse(machine.canTransition(ManuscriptStatus.RETROED, ManuscriptStatus.DRAFT));
        assertFalse(machine.canTransition(ManuscriptStatus.RETROED, ManuscriptStatus.PUBLISHED));
    }

    /** requireTransition：非法流转抛 BusinessException，错误码 = STATUS_TRANSITION_ILLEGAL */
    @Test
    void requireTransitionThrowsWithErrorCode() {
        BusinessException ex = assertThrows(BusinessException.class, () -> machine
                .requireTransition(ManuscriptStatus.DRAFT, ManuscriptStatus.PUBLISHED));
        assertEquals(ErrorCode.STATUS_TRANSITION_ILLEGAL, ex.getErrorCode());
        assertTrue(ex.getMessage().contains("草稿"), "提示应含起始状态中文标签");
    }

    /** requireTransition：合法流转不抛异常 */
    @Test
    void requireTransitionPassesForLegal() {
        assertDoesNotThrow(() -> machine
                .requireTransition(ManuscriptStatus.DRAFT, ManuscriptStatus.AI_REVIEWING));
    }
}