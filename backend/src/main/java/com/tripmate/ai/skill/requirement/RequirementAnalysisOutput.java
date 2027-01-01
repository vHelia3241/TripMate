package com.tripmate.ai.skill.requirement;

import com.tripmate.planning.dto.TravelRequirement;

import java.util.List;

/**
 * 需求分析 Skill 的输出
 *
 * @param requirement       结构化需求，字段为空表示"用户未提供"，不是 0 也不是编造值
 * @param missingFields     缺失的关键信息字段名，供上层决定是否追问
 * @param conflicts         需求冲突描述，例如"说了三天却给了五天的日期"
 * @param followUpQuestions 需要向用户追问的问题，展示给前端
 */
public record RequirementAnalysisOutput(
        TravelRequirement requirement,
        List<String> missingFields,
        List<String> conflicts,
        List<String> followUpQuestions) {
}
