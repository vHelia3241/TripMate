package com.tripmate.planning.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 版本列表项
 *
 * <p>列表不返回每日明细，避免一次查询把整份行程都带出来。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ItineraryVersionSummaryResponse {

    private Long id;

    private Integer versionNumber;

    /** 生成该版本的规划会话 ID；手工恢复的版本为空 */
    private Long sourceSessionId;

    private String changeReason;

    /** 是否为旅行计划当前使用的版本 */
    private boolean current;

    /** 行程天数，用于列表展示 */
    private Integer dayCount;

    private LocalDateTime createdAt;
}
