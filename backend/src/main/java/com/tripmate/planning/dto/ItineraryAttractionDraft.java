package com.tripmate.planning.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalTime;

/**
 * 草稿中的单个景点安排
 *
 * <p>arrivalTime 与 visitDuration 在正式版本表中均为 NOT NULL，
 * 因此确认时必须提供，缺失由参数校验直接拦截。</p>
 */
@Data
public class ItineraryAttractionDraft {

    /** 必须是 attraction 表中已存在的外部景点 ID */
    @NotNull(message = "景点 ID 不能为空")
    private Long attractionId;

    /** 当日内排序，从 0 开始 */
    @NotNull(message = "景点排序不能为空")
    @Min(value = 0, message = "景点排序不能为负数")
    private Integer sortOrder;

    @NotNull(message = "预计到达时间不能为空")
    private LocalTime arrivalTime;

    /** 游览时长（分钟） */
    @NotNull(message = "游览时长不能为空")
    @Min(value = 1, message = "游览时长至少为 1 分钟")
    private Integer visitDuration;

    @Size(max = 1000, message = "备注长度不能超过1000字")
    private String notes;
}
