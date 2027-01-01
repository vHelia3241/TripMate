package com.tripmate.ai.skill.requirement;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 需求分析 Skill 的输入
 *
 * <p>除了用户原话，还带上旅行计划已有的信息：用户可能只说"帮我排个三天行程"，
 * 城市与日期已经在计划里填过，这些信息应当作为上下文补全，而不是重复追问。</p>
 *
 * <p>所有上下文字段都允许为 null，表示计划里也没填。</p>
 *
 * @param rawRequirement 用户本次提交的自然语言原话
 * @param planCity       旅行计划中已填的城市
 * @param planStartDate  旅行计划中已填的开始日期
 * @param planEndDate    旅行计划中已填的结束日期
 * @param planBudget     旅行计划中已填的总预算（人民币元）
 */
public record RequirementAnalysisInput(
        String rawRequirement,
        String planCity,
        LocalDate planStartDate,
        LocalDate planEndDate,
        BigDecimal planBudget) {
}
