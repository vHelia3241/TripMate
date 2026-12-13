package com.tripmate.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("planning_session")
public class PlanningSession {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private Long travelPlanId;
    private String status;
    // 原始需求
    private String originalRequirement;
    // 当前需求快照
    private String currentRequirement;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}