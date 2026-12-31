package com.tripmate.ai.skill;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 四个 AI Skill 的类型标识
 *
 * <p>code 用于日志与执行记录定位，version 是 Skill 版本：
 * 调整 Skill 的职责或提示词结构时递增，便于对比不同版本的执行效果。</p>
 */
@Getter
@RequiredArgsConstructor
public enum SkillType {

    // 需求分析 Skill
    REQUIREMENT_ANALYSIS("requirement-analysis", "v1"),
    // 景点推荐 Skill
    ATTRACTION_RECOMMENDATION("attraction-recommendation", "v1"),
    // 行程规划 Skill
    ITINERARY_PLANNING("itinerary-planning", "v1"),
    // 行程调整 Skill
    ITINERARY_ADJUSTMENT("itinerary-adjustment", "v1");

    private final String code;
    private final String version;
}
