package com.tripmate.planning.dto;

import com.tripmate.planning.enums.PlanningSessionStatus;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 规划会话响应
 *
 * <p>不返回 userId，归属关系只用于服务端鉴权。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PlanningSessionResponse {

    private Long id;

    private Long travelPlanId;

    private PlanningSessionStatus status;

    /** 首次提交的需求快照 */
    private TravelRequirement originalRequirement;

    /** 当前需求快照（最近一次提交） */
    private TravelRequirement currentRequirement;

    /** 最新修订号；没有修订记录时为 0 */
    private Integer latestRevisionNo;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
