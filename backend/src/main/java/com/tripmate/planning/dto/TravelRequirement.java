package com.tripmate.planning.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * 结构化旅行需求快照
 *
 * <p>由需求分析 Skill 输出、经 Java 业务校验后写入 planning_session 的 TEXT 列（JSON 文本）。
 * 所有字段都允许为空：用户没说的信息保持 null，表示"未知、待追问"，
 * 不得用 0 或编造值填充。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TravelRequirement {

    /** 用户原始自然语言输入，保留原话便于追溯 */
    private String rawText;

    /** 目的地城市；目的地推荐阶段可能为空 */
    private String city;

    private LocalDate startDate;

    private LocalDate endDate;

    /** 游玩天数；日期确定时与 endDate - startDate + 1 一致 */
    private Integer numDays;

    /** 总预算；为空表示尚未确定 */
    private BigDecimal totalBudget;

    /** 出行人数 */
    private Integer travelerCount;

    /** 兴趣偏好，如"美食""博物馆" */
    private List<String> interests;
}
