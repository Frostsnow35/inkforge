package com.inkforge.agent.writer;

/** Applies to AI drafts only; manual editing and finalization remain the author's choice. */
public final class WritingLength {
    public static final int MINIMUM = 150;
    public static final String GUIDANCE = "本次写作正文至少150字，通常写到300至500字；作者要求更长则按要求展开。"
            + "标题、标签、标点与空白不计入150字。不靠重复、空话或虚构经历凑字数，展开已有素材的细节、观察和思考。";
    private WritingLength() {}
    public static long count(String body) {
        return body == null ? 0 : body.codePoints().filter(Character::isLetterOrDigit).count();
    }
    public static boolean sufficient(String body) { return count(body) >= MINIMUM; }
    public static void require(String body) {
        if (!sufficient(body)) throw new com.inkforge.common.api.BusinessException(
                com.inkforge.common.api.ErrorCode.LLM_CALL_FAILED,
                "这版正文仅" + count(body) + "字，请补充到至少150字后再采用；可以让AI继续展开。");
    }
}
