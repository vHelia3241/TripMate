package com.tripmate.planning.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 确认行程草稿请求
 *
 * <p>草稿不落库：前端/Agent 生成草稿后，由用户在界面上确认，
 * 确认时把整份草稿提交给后端。后端完成归属校验、行程校验和事务写入，
 * 通过后才生成新的正式版本。</p>
 */
@Data
public class ConfirmItineraryRequest {

    @Valid
    @NotEmpty(message = "行程草稿不能为空")
    private List<ItineraryDayDraft> days;

    /** 版本变更原因，如"调整第二天景点"；为空时由服务端生成默认说明 */
    @Size(max = 255, message = "变更原因长度不能超过255字")
    private String changeReason;
}
