package com.tripmate.ai.skill;

import java.util.List;

/**
 * Skill 执行的统一输出信封
 *
 * <p>无论哪个 Skill，对外都返回同一种结构，原因有三：</p>
 * <ol>
 *   <li>TravelAgentService 可以用统一方式记录执行结果（Skill / Prompt 版本、耗时、成功与否）；</li>
 *   <li>warnings 用来携带"结果可用但有瑕疵"的信息（如缺失字段、需求冲突），不当作失败；</li>
 *   <li>调用方不需要为每个 Skill 写一套异常与结果处理。</li>
 * </ol>
 *
 * @param skillName     Skill 标识，见 {@link SkillType#getCode()}
 * @param skillVersion  Skill 版本，见 {@link SkillType#getVersion()}
 * @param promptVersion 本次实际使用的提示词版本
 * @param success       是否成功产出可用的结构化结果
 * @param data          Skill 输出 DTO；失败时为 null
 * @param warnings      非致命问题（缺失信息、冲突提示等），成功时也可能非空
 * @param durationMs    执行耗时（毫秒），用于观测与版本对比
 */
public record SkillResult<T>(
        String skillName,
        String skillVersion,
        String promptVersion,
        boolean success,
        T data,
        List<String> warnings,
        long durationMs) {

    // 成功静态工厂
    public static <T> SkillResult<T> success(SkillType type, String promptVersion,
                                             T data, List<String> warnings, long durationMs) {
        return new SkillResult<>(type.getCode(), type.getVersion(), promptVersion,
                true, data, warnings == null ? List.of() : List.copyOf(warnings), durationMs);
    }

    // 失败静态工厂
    public static <T> SkillResult<T> failure(SkillType type, String promptVersion,
                                             String reason, long durationMs) {
        return new SkillResult<>(type.getCode(), type.getVersion(), promptVersion,
                false, null, List.of(reason), durationMs);
    }
}