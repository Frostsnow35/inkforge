package com.inkforge.manuscript.version;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * 段落级 diff 组装器（B-11，任务 M1-3 简化实现）。
 *
 * <p>经典 LCS 动态规划做段落对齐，输出操作序列：EQUAL / INSERT / DELETE；
 * 前端将相邻的 DELETE+INSERT 组合渲染为"修改"。不引入外部 diff 库；
 * 若后续需要词级精细 diff（P1），可升级为 token 级对比。
 */
public final class DiffAssembler {

    private DiffAssembler() {
    }

    /** 单条对齐操作：op = EQUAL / INSERT / DELETE */
    public record DiffOp(String op, String text) {
    }

    /**
     * 段落级 diff：按空行/换行切段，LCS 对齐。
     *
     * @param oldText 旧版本正文
     * @param newText 新版本正文
     */
    public static List<DiffOp> diff(String oldText, String newText) {
        List<String> oldParas = paragraphs(oldText);
        List<String> newParas = paragraphs(newText);
        int n = oldParas.size();
        int m = newParas.size();

        // dp[i][j] = oldParas[i..] 与 newParas[j..] 的 LCS 长度
        int[][] dp = new int[n + 1][m + 1];
        for (int i = n - 1; i >= 0; i--) {
            for (int j = m - 1; j >= 0; j--) {
                if (Objects.equals(oldParas.get(i), newParas.get(j))) {
                    dp[i][j] = dp[i + 1][j + 1] + 1;
                } else {
                    dp[i][j] = Math.max(dp[i + 1][j], dp[i][j + 1]);
                }
            }
        }

        List<DiffOp> ops = new ArrayList<>();
        int i = 0;
        int j = 0;
        while (i < n && j < m) {
            if (Objects.equals(oldParas.get(i), newParas.get(j))) {
                ops.add(new DiffOp("EQUAL", newParas.get(j)));
                i++;
                j++;
            } else if (dp[i + 1][j] >= dp[i][j + 1]) {
                ops.add(new DiffOp("DELETE", oldParas.get(i)));
                i++;
            } else {
                ops.add(new DiffOp("INSERT", newParas.get(j)));
                j++;
            }
        }
        while (i < n) {
            ops.add(new DiffOp("DELETE", oldParas.get(i)));
            i++;
        }
        while (j < m) {
            ops.add(new DiffOp("INSERT", newParas.get(j)));
            j++;
        }
        return ops;
    }

    /** 段落切分：换行切分、去空白行（简化约定） */
    private static List<String> paragraphs(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        return Arrays.stream(text.split("\\r?\\n+"))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }
}