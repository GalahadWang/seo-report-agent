package com.seo.agent.exception;

/**
 * 章节 JSON 不合格或字段校验失败。阶段 4 捕获后重试同一模型，再决定是否降级。
 */
public class InvalidSectionOutputException extends RuntimeException {

    public InvalidSectionOutputException(String message) {
        super(message);
    }

    public InvalidSectionOutputException(String message, Throwable cause) {
        super(message, cause);
    }
}
