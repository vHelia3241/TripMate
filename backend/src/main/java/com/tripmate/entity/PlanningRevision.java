package com.tripmate.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("planning_revision")
public class PlanningRevision {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long sessionId;
    private Integer revisionNo;
    // 修改类型
    private String changeType;
    private String userInput;
    // 需求快照
    private String requirementSnapshot;
    private LocalDateTime createdAt;
}