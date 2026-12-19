package com.inkforge.llm.provider;

/**
 * 连通性测试结果（F-2，任务 M0-6）。
 *
 * @param success   是否连通
 * @param message   人读结论（中文，展示于设置页）
 * @param errorKind 失败类别（网络错/鉴权错/接口错区分，验收要求）
 */
public record ConnectivityResult(boolean success, String message, ErrorKind errorKind) {

    public enum ErrorKind { NONE, NETWORK, AUTH, API_ERROR, OTHER }

    public static ConnectivityResult ok(String message) {
        return new ConnectivityResult(true, message, ErrorKind.NONE);
    }

    public static ConnectivityResult network(String message) {
        return new ConnectivityResult(false, "网络异常，无法连接 Provider：" + message, ErrorKind.NETWORK);
    }

    public static ConnectivityResult auth(String message) {
        return new ConnectivityResult(false, "鉴权失败，请检查 API Key：" + message, ErrorKind.AUTH);
    }

    public static ConnectivityResult apiError(String message) {
        return new ConnectivityResult(false, "Provider 接口返回错误：" + message, ErrorKind.API_ERROR);
    }

    public static ConnectivityResult other(String message) {
        return new ConnectivityResult(false, "连通性测试失败：" + message, ErrorKind.OTHER);
    }
}