package com.tripmate.ai.skill.requirement;

import com.tripmate.ai.client.AiChatClient;
import com.tripmate.ai.prompt.PromptRegistry;
import com.tripmate.ai.skill.SkillResult;
import com.tripmate.ai.skill.SkillType;
import com.tripmate.ai.skill.StructuredOutputParser;
import com.tripmate.common.exception.BusinessException;
import com.tripmate.common.exception.ErrorCode;
import com.tripmate.planning.dto.TravelRequirement;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 需求分析 Skill 单元测试
 *
 * <p>模型调用被 mock，因此这里验证的是 Skill 自身的职责：
 * 提示词拼装、结构化解析、原话回填、异常映射，与模型的实际效果无关。</p>
 */
@SpringBootTest
@ActiveProfiles("test")
class RequirementAnalysisSkillTest {

    private static final String MODEL_OUTPUT = """
            {
              "requirement": {
                "city": "杭州",
                "startDate": "2026-05-01",
                "endDate": "2026-05-03",
                "numDays": 3,
                "totalBudget": 3000,
                "travelerCount": 2,
                "interests": ["美食", "博物馆"]
              },
              "missingFields": [],
              "conflicts": [],
              "followUpQuestions": []
            }
            """;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PromptRegistry promptRegistry;

    private AiChatClient aiChatClient;
    private RequirementAnalysisSkill skill;

    @BeforeEach
    void setUp() {
        aiChatClient = mock(AiChatClient.class);
        skill = new RequirementAnalysisSkill(aiChatClient,
                promptRegistry,
                new StructuredOutputParser(objectMapper));
    }

    @Test
    void typeIsRequirementAnalysis() {
        assertEquals(SkillType.REQUIREMENT_ANALYSIS, skill.type());
    }

    @Test
    void executeReturnsStructuredRequirement() {
        when(aiChatClient.complete(anyString(), anyString(), anyString())).thenReturn(MODEL_OUTPUT);

        SkillResult<RequirementAnalysisOutput> result = skill.execute(input());

        assertTrue(result.success());
        assertEquals("requirement-analysis", result.skillName());
        assertEquals("v1", result.skillVersion());
        assertEquals("v1", result.promptVersion());

        TravelRequirement requirement = result.data().requirement();
        assertEquals("杭州", requirement.getCity());
        assertEquals(LocalDate.of(2026, 5, 1), requirement.getStartDate());
        assertEquals(LocalDate.of(2026, 5, 3), requirement.getEndDate());
        assertEquals(3, requirement.getNumDays());
        assertEquals(0, new BigDecimal("3000").compareTo(requirement.getTotalBudget()));
        assertEquals(2, requirement.getTravelerCount());
        assertEquals(List.of("美食", "博物馆"), requirement.getInterests());
    }

    @Test
    void rawTextIsFilledByServerNotByModel() {
        when(aiChatClient.complete(anyString(), anyString(), anyString())).thenReturn(MODEL_OUTPUT);

        SkillResult<RequirementAnalysisOutput> result = skill.execute(input());

        assertEquals("帮我安排杭州三天行程，预算三千", result.data().requirement().getRawText());
    }

    @Test
    void userPromptContainsRawTextAndPlanContext() {
        when(aiChatClient.complete(anyString(), anyString(), anyString())).thenReturn(MODEL_OUTPUT);

        skill.execute(new RequirementAnalysisInput("想去西湖", "杭州",
                LocalDate.of(2026, 5, 1), null, new BigDecimal("2000")));

        verify(aiChatClient).complete(eq("requirement-analysis"), anyString(),
                org.mockito.ArgumentMatchers.contains("想去西湖"));
    }

    @Test
    void codeFenceWrappedOutputIsParsed() {
        when(aiChatClient.complete(anyString(), anyString(), anyString()))
                .thenReturn("```json\n" + MODEL_OUTPUT + "```");

        SkillResult<RequirementAnalysisOutput> result = skill.execute(input());

        assertEquals("杭州", result.data().requirement().getCity());
    }

    @Test
    void invalidJsonIsMappedToAiResponseInvalid() {
        when(aiChatClient.complete(anyString(), anyString(), anyString()))
                .thenReturn("抱歉，我无法理解这个需求");

        BusinessException e = assertThrows(BusinessException.class, () -> skill.execute(input()));
        assertEquals(ErrorCode.AI_RESPONSE_INVALID.getCode(), e.getCode());
    }

    /**
     * 模型给出"三天"却给了五天的日期范围：服务端按日期纠正天数，并追加一条冲突提示
     */
    @Test
    void conflictingDaysAreReportedAsWarnings() {
        when(aiChatClient.complete(anyString(), anyString(), anyString())).thenReturn("""
                {
                  "requirement": {"city": "杭州", "startDate": "2026-05-01", "endDate": "2026-05-05",
                                  "numDays": 3, "totalBudget": null, "travelerCount": null, "interests": []},
                  "missingFields": ["totalBudget"],
                  "conflicts": ["用户说三天，但日期范围是五天"],
                  "followUpQuestions": ["你计划玩三天还是五天？"]
                }
                """);

        SkillResult<RequirementAnalysisOutput> result = skill.execute(input());

        // 模型报的 1 条 + 服务端按日期算出的 1 条
        assertEquals(2, result.data().conflicts().size());
        assertTrue(result.data().conflicts().stream().anyMatch(conflict -> conflict.contains("5 天")));
        assertEquals(result.data().conflicts(), result.warnings());
        assertEquals(List.of("totalBudget"), result.data().missingFields());
        // 以日期为准，天数被纠正为 5
        assertEquals(5, result.data().requirement().getNumDays());
    }

    /**
     * 模型只给日期没给天数时不能报空指针，天数应由日期推导
     */
    @Test
    void daysAreDerivedFromDatesWhenModelOmitsNumDays() {
        when(aiChatClient.complete(anyString(), anyString(), anyString())).thenReturn("""
                {
                  "requirement": {"city": "杭州", "startDate": "2026-05-01", "endDate": "2026-05-03",
                                  "numDays": null, "totalBudget": 3000, "travelerCount": 2, "interests": []},
                  "missingFields": [], "conflicts": [], "followUpQuestions": []
                }
                """);

        SkillResult<RequirementAnalysisOutput> result = skill.execute(input());

        assertEquals(3, result.data().requirement().getNumDays());
        assertTrue(result.data().conflicts().isEmpty());
    }

    private RequirementAnalysisInput input() {
        return new RequirementAnalysisInput("帮我安排杭州三天行程，预算三千", "杭州", null, null, null);
    }
}
