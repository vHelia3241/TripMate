package com.tripmate.ai.skill.requirement;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * 需求分析 Skill 的模型原始输出载荷
 *
 * <p>这个 record 只负责"接住"模型返回的 JSON，不承载业务规则：
 * 字段是否合法、缺失信息怎么补、冲突怎么提示，都在 Skill 内单独处理。
 * 与模型约定的 JSON 结构见 {@code prompts/requirement-analysis/system-v1.st}。</p>
 *
 * @param requirement       结构化的需求主体
 * @param missingFields     用户没提供的关键信息字段名
 * @param conflicts         用户说法中自相矛盾的地方
 * @param followUpQuestions 需要向用户追问的问题
 */
public record RequirementAnalysisPayload(
        Requirement requirement,
        List<String> missingFields,
        List<String> conflicts,
        List<String> followUpQuestions) {

    /**
     * 与 TravelRequirement 字段一一对应的需求主体
     */
    public record Requirement(
            String city,
            LocalDate startDate,
            LocalDate endDate,
            Integer numDays,
            BigDecimal totalBudget,
            Integer travelerCount,
            List<String> interests) {
    }
}
