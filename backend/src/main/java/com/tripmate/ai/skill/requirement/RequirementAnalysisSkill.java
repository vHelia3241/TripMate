package com.tripmate.ai.skill.requirement;

import com.tripmate.ai.client.AiChatClient;
import com.tripmate.ai.prompt.PromptRegistry;
import com.tripmate.ai.skill.AiSkill;
import com.tripmate.ai.skill.SkillResult;
import com.tripmate.ai.skill.SkillType;
import com.tripmate.ai.skill.StructuredOutputParser;
import com.tripmate.common.exception.BusinessException;
import com.tripmate.common.exception.ErrorCode;
import com.tripmate.planning.dto.TravelRequirement;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 需求分析 Skill：把自然语言旅行需求转成结构化需求
 *
 * <p>流程固定三步：取提示词 → 调模型 → 解析并校验结果。不碰数据库、不改正式计划。</p>
 *
 * <p>模型只负责"理解"，确定性规则由 Java 负责：天数与日期是否自洽、
 * 缺失信息如何提示，都不能交给模型判断。</p>
 */
@Component
@RequiredArgsConstructor
public class RequirementAnalysisSkill implements AiSkill<RequirementAnalysisInput, RequirementAnalysisOutput> {

    /** 提示词版本：改提示词时同步递增，便于对比不同版本的执行效果 */
    public static final String PROMPT_VERSION = "v1";

    private static final String SYSTEM_PROMPT = "prompts/requirement-analysis/system-v1.st";
    private static final String USER_PROMPT = "prompts/requirement-analysis/user-v1.st";

    private final AiChatClient aiChatClient;
    private final PromptRegistry promptRegistry;
    private final StructuredOutputParser outputParser;

    @Override
    public SkillType type() {
        return SkillType.REQUIREMENT_ANALYSIS;
    }

    @Override
    public SkillResult<RequirementAnalysisOutput> execute(RequirementAnalysisInput input) {
        long start = System.currentTimeMillis();

        String systemPrompt = promptRegistry.get(SYSTEM_PROMPT);
        String userPrompt = buildUserPrompt(input);
        String rawOutput = aiChatClient.complete(type().getCode(), systemPrompt, userPrompt);

        RequirementAnalysisOutput output = parse(rawOutput, input);
        long duration = System.currentTimeMillis() - start;

        List<String> warnings = new ArrayList<>(output.conflicts());

        return SkillResult.success(type(), PROMPT_VERSION, output, warnings, duration);
    }

    /**
     * 拼装用户提示词：把用户原话与计划已有信息一起交给模型
     */
    String buildUserPrompt(RequirementAnalysisInput input) {
        Map<String, String> variables = new LinkedHashMap<>();
        variables.put("rawRequirement", input.rawRequirement());
        variables.put("planCity", input.planCity());
        variables.put("planStartDate", Objects.toString(input.planStartDate(), null));
        variables.put("planEndDate", Objects.toString(input.planEndDate(), null));
        variables.put("planBudget", Objects.toString(input.planBudget(), null));
        return promptRegistry.render(USER_PROMPT, variables);
    }

    /**
     * 解析模型输出，并补上模型给不了的确定性信息
     */
    RequirementAnalysisOutput parse(String rawOutput, RequirementAnalysisInput input) {
        RequirementAnalysisPayload payload =
                outputParser.parse(rawOutput, RequirementAnalysisPayload.class, type().getCode());

        if (payload == null || payload.requirement() == null) {
            throw new BusinessException(ErrorCode.AI_RESPONSE_INVALID, "模型未返回结构化需求");
        }

        TravelRequirement requirement = toRequirement(payload.requirement(), input.rawRequirement());
        return validate(requirement, payload);
    }

    /**
     * 模型载荷 → 业务需求快照
     *
     * <p>rawText 只能由服务端回填：模型看不到"原话"的边界，容易截断或改写。</p>
     */
    private TravelRequirement toRequirement(RequirementAnalysisPayload.Requirement source, String rawRequirement) {
        return TravelRequirement.builder()
                .rawText(rawRequirement)
                .city(source.city())
                .startDate(source.startDate())
                .endDate(source.endDate())
                .numDays(source.numDays())
                .totalBudget(source.totalBudget())
                .travelerCount(source.travelerCount())
                .interests(source.interests())
                .build();
    }

    /**
     * 确定性校验：模型不负责判断对错，只负责提取
     *
     * <p>规则：</p>
     * <ul>
     *   <li>日期齐全时以日期为准反推天数；与模型给的天数不一致只记冲突，不拒绝请求；</li>
     *   <li>预算为空或非正数时置 null 并记入缺失项——用户没填预算属于正常情况；</li>
     *   <li>城市缺失、日期不全时记入缺失项，由前端追问；</li>
     *   <li>只有拿不到可用数据（空响应、脏 JSON）才抛 502，这里一律不抛。</li>
     * </ul>
     *
     * <p>当前规则：日期优先、缺失信息进 missingFields 由前端追问，这里不抛异常。</p>
     */
    private RequirementAnalysisOutput validate(TravelRequirement requirement, RequirementAnalysisPayload payload) {
        List<String> conflicts = new ArrayList<>(safeList(payload.conflicts()));
        List<String> missing = new ArrayList<>(safeList(payload.missingFields()));
        Integer numDays = requirement.getNumDays();

        // 1. 日期与天数
        if (requirement.getStartDate() != null && requirement.getEndDate() != null) {
            long realDays = ChronoUnit.DAYS.between(requirement.getStartDate(), requirement.getEndDate()) + 1;
            // numDays 可能为 null（模型只给了日期），必须先判空再比较，否则拆箱会 NPE
            if (numDays != null && realDays != numDays) {
                conflicts.add("天数和日期不一致，按日期应为 " + realDays + " 天");
            }
            requirement.setNumDays((int) realDays);
        } else {
            missing.add("startDate/endDate/numDays");
        }

        // 2. 旅行人数校验：非法值只清洗，人数可以默认按 1 人处理
        Integer travelerCount = requirement.getTravelerCount();
        if (travelerCount != null && travelerCount <= 0) {
            requirement.setTravelerCount(null);
        }

        // 3. 预算校验
        if (requirement.getTotalBudget() == null || requirement.getTotalBudget().signum() <= 0) {
            requirement.setTotalBudget(null);
            missing.add("totalBudget");
        }

        // 4. 信息补全校验
        if (requirement.getCity() == null || requirement.getCity().isEmpty()) {
            if (requirement.getStartDate() != null && requirement.getEndDate() != null) {
                missing.add("city");
            }
        }

        // 5. 信息冲突校验：模型的 conflicts 已收进上面的列表，无需再追加汇总条目

        List<String> followUpQuestions = safeList(payload.followUpQuestions());
        // 模型可能已经报过同样的条目，去重后再返回
        return new RequirementAnalysisOutput(
                requirement,
                missing.stream().distinct().toList(),
                conflicts.stream().distinct().toList(),
                List.copyOf(followUpQuestions));
    }

    /**
     * 安全转换为不可变列表：避免模型输出被篡改
     */
    private List<String> safeList(List<String> source) {
        return source == null ? List.of() : List.copyOf(source);
    }
}
