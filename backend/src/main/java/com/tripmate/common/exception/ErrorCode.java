package com.tripmate.common.exception;

import lombok.Getter;

@Getter
public enum ErrorCode {

    BAD_REQUEST(400, "请求参数错误"),
    REQUEST_BODY_MALFORMED(400, "请求体格式错误"),
    UNAUTHORIZED(401, "未授权"),
    FORBIDDEN(403, "禁止访问"),
    NOT_FOUND(404, "资源不存在"),
    USERNAME_ALREADY_EXISTS(409, "用户名已存在"),
    LOGIN_FAILED(401, "用户名或密码错误"),
    AI_RESPONSE_INVALID(502, "AI 返回结果不可用"),
    AI_SERVICE_UNAVAILABLE(503, "AI 服务暂不可用，请稍后重试"),
    GATEWAY_TIMEOUT(504, "AI 服务响应超时，请稍后重试"),
    INTERNAL_SERVER_ERROR(500, "服务器内部错误"),
    INVALID_REQUEST(400, "无效请求");

    private final int code;
    private final String message;

    ErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }
}