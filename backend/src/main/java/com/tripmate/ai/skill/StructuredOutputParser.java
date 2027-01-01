package com.tripmate.ai.skill;

import com.tripmate.common.exception.BusinessException;
import com.tripmate.common.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * 模型结构化输出的统一解析器
 *
 * <p>模型常见输出瑕疵有两个，这里统一处理：</p>
 * <ol>
 *   <li>把 JSON 包在 ```json 代码块里；</li>
 *   <li>返回的不是合法 JSON。</li>
 * </ol>
 *
 * <p>解析失败一律按 502 处理：模型返回了不可用的数据，属于上游问题，
 * 不能让它以 500 的形式暴露给前端。解析成功不代表数据正确，
 * 字段级的业务校验仍由各 Skill 自己完成。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StructuredOutputParser {

    private final ObjectMapper objectMapper;

    /**
     * 把模型输出解析为目标 DTO
     *
     * @param rawOutput 大模型返回的原始字符串
     * @param target    目标类型
     * @param skillName 调用方 Skill，用于日志定位
     */
    public <T> T parse(String rawOutput, Class<T> target, String skillName) {
        String json = stripCodeFence(rawOutput);
        try {
            // JSON 字符串 → Java 对象
            return objectMapper.readValue(json, target);
        } catch (Exception e) {
            log.error("模型输出解析失败: skill={}, 输出前 200 字={}", skillName, abbreviate(json), e);
            throw new BusinessException(ErrorCode.AI_RESPONSE_INVALID);
        }
    }

    /**
     * 去掉模型额外包裹的 ```json ... ``` 代码块标记
     */
    String stripCodeFence(String rawOutput) {
        if (rawOutput == null) {
            return "";
        }
        String text = rawOutput.trim();
        if (!text.startsWith("```")) {
            return text;
        }
        int firstLineEnd = text.indexOf('\n');
        if (firstLineEnd < 0) {
            return text;
        }
        int closing = text.lastIndexOf("```");
        if (closing <= firstLineEnd) {
            return text;
        }
        return text.substring(firstLineEnd + 1, closing).trim();
    }

    /**
     * 截断字符串，太长只保留前 200 字符，避免日志打超大文本
     */
    private String abbreviate(String text) {
        return text.length() <= 200 ? text : text.substring(0, 200);
    }
}
