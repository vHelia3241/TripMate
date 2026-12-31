package com.tripmate.ai.prompt;

import com.tripmate.common.exception.BusinessException;
import com.tripmate.common.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;
import org.springframework.util.StreamUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 提示词集中读取入口
 *
 * <p>提示词只放在 {@code resources/prompts} 下，业务代码不写死提示词文本，
 * 这样改提示词不需要改 Java 代码，也能一眼看出当前有哪些版本。</p>
 *
 * <p>约定：模板里用 {@code {变量名}} 占位；带 JSON 示例的模板不要走 {@link #render}，
 * 否则 JSON 花括号会被误判为占位符。</p>
 */
@Component
@RequiredArgsConstructor
public class PromptRegistry {

    private static final String PREFIX = "classpath:";

    private final ResourceLoader resourceLoader;

    /** 模板只读且体积小，首次加载后缓存，避免每次调用都读文件 */
    private final Map<String, String> cache = new ConcurrentHashMap<>();

    /**
     * 读取模板原文
     *
     * @param path 相对 resources 的路径，如 {@code prompts/requirement-analysis/system-v1.st}
     */
    public String get(String path) {
        return cache.computeIfAbsent(path, this::load);
    }

    /**
     * 读取模板并替换占位符
     *
     * @param path      模板路径
     * @param variables 变量名 → 值；值为 null 时按"未知"填充
     */
    public String render(String path, Map<String, String> variables) {
        String template = get(path);
        if (variables == null || variables.isEmpty()) {
            return template;
        }
        String result = template;
        for (Map.Entry<String, String> entry : variables.entrySet()) {
            String value = entry.getValue() == null ? "未知" : entry.getValue();
            result = result.replace("{" + entry.getKey() + "}", value);
        }
        return result;
    }

    private String load(String path) {
        Resource resource = resourceLoader.getResource(PREFIX + path);
        if (!resource.exists()) {
            throw new BusinessException(ErrorCode.INTERNAL_SERVER_ERROR, "提示词模板不存在：" + path);
        }
        try {
            return StreamUtils.copyToString(resource.getInputStream(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.INTERNAL_SERVER_ERROR, "提示词模板读取失败：" + path);
        }
    }
}
