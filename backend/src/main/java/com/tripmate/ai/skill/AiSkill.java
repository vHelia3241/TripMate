package com.tripmate.ai.skill;

/**
 * AI Skill 的统一契约
 *
 * <p>Skill 只负责"专业任务"：接收结构化输入、调用模型、产出结构化输出。
 * 不操作数据库、不改正式行程、不做业务规则校验——这些属于 PlanningService。</p>
 *
 * <p>输入输出都用专用 DTO，禁止用 Map 或裸字符串传递业务数据，
 * 否则 Skill 之间会退化成隐式耦合，无法独立测试。</p>
 *
 * @param <I> 输入 DTO
 * @param <O> 输出 DTO
 */
public interface AiSkill<I, O> {

    /**
     * 本 Skill 的类型标识
     */
    SkillType type();

    /**
     * 执行 Skill
     *
     * @param input 结构化输入
     * @return 统一输出信封；模型超时/失败时抛出 {@code BusinessException}（503 / 504）
     */
    SkillResult<O> execute(I input);
}
