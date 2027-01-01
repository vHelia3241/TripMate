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
        validate(requirement, payload);

        return new RequirementAnalysisOutput(
                requirement,
                safeList(payload.missingFields()),
                safeList(payload.conflicts()),
                safeList(payload.followUpQuestions()));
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
     * <p>TODO 待你实现（这一步是本 Skill 的核心）：</p>
     * <ul>
     *   <li>startDate / endDate 与 numDays 是否自洽：日期齐全时按日期反推天数，与模型给的天数比对；</li>
     *   <li>numDays、travelerCount、totalBudget 是否为负数或 0 这类非法值；</li>
     *   <li>city 是否为空但日期齐全（缺失信息应进入 missingFields，而不是静默通过）；</li>
     *   <li>校验不通过时，是写进 conflicts 交给用户确认，还是直接拒绝，需要你定规则。</li>
     * </ul>
     */
    private void validate(TravelRequirement requirement, RequirementAnalysisPayload payload) {
        // TODO 待实现
    }

    private List<String> safeList(List<String> source) {
        return source == null ? List.of() : List.copyOf(source);
    }
}
