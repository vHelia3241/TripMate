package com.tripmate.ai.prompt;

import com.tripmate.common.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.DefaultResourceLoader;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 提示词读取测试：验证模板存在、占位符替换与缺失模板的报错方式
 */
class PromptRegistryTest {

    private static final String SYSTEM_PROMPT = "prompts/requirement-analysis/system-v1.st";
    private static final String USER_PROMPT = "prompts/requirement-analysis/user-v1.st";

    private final PromptRegistry registry = new PromptRegistry(new DefaultResourceLoader());

    @Test
    void systemPromptContainsOutputContract() {
        String template = registry.get(SYSTEM_PROMPT);

        assertTrue(template.contains("只输出 JSON"));
        assertTrue(template.contains("missingFields"));
        assertTrue(template.contains("conflicts"));
    }

    @Test
    void renderReplacesPlaceholders() {
        String rendered = registry.render(USER_PROMPT, Map.of(
                "rawRequirement", "想去杭州吃三天",
                "planCity", "杭州",
                "planStartDate", "2026-05-01",
                "planEndDate", "2026-05-03",
                "planBudget", "3000"));

        assertTrue(rendered.contains("想去杭州吃三天"));
        assertTrue(rendered.contains("2026-05-01"));
        assertFalse(rendered.contains("{rawRequirement}"));
    }

    /**
     * 计划信息为空时应填"未知"，而不是把占位符原样交给模型
     */
    @Test
    void nullVariableIsFilledWithUnknown() {
        Map<String, String> variables = new HashMap<>();
        variables.put("rawRequirement", "想去杭州");
        variables.put("planCity", null);
        variables.put("planStartDate", null);
        variables.put("planEndDate", null);
        variables.put("planBudget", null);

        String rendered = registry.render(USER_PROMPT, variables);

        assertTrue(rendered.contains("未知"));
        assertFalse(rendered.contains("{planCity}"));
    }

    @Test
    void missingTemplateFailsFast() {
        BusinessException e = assertThrows(BusinessException.class,
                () -> registry.get("prompts/not-exists/system-v1.st"));

        assertEquals(500, e.getCode());
    }
}
