package com.tripmate.planning.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 正式行程版本详情
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ItineraryVersionResponse {

    private Long id;

    private Long travelPlanId;

    private Integer versionNumber;

    /** 生成该版本的规划会话 ID；手工恢复的版本为空 */
    private Long sourceSessionId;

    private String changeReason;

    /** 是否为旅行计划当前使用的版本 */
    private boolean current;

    private List<ItineraryDayResponse> days;

    private LocalDateTime createdAt;
}
