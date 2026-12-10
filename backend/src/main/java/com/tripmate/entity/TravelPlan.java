package com.tripmate.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("travel_plan")
public class TravelPlan {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String title;
    private String city;
    /**
     * updateStrategy = ALWAYS：更新时无论是否为 null 都写入，
     * 否则 MP 默认跳过 null 字段，用户"清空日期"的操作会不生效。
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDate startDate;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDate endDate;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Integer numDays;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal totalBudget;
    private Long currentVersionId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}