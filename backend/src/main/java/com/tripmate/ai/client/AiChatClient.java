package com.tripmate.ai.client;

import com.tripmate.common.exception.BusinessException;
import com.tripmate.common.exception.ErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.retry.NonTransientAiException;
import org.springframework.ai.retry.TransientAiException;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;

/**
 * 大模型调用的统一出入口
 *
 * <p>所有 Skill 只面向本类调用模型，不直接接触 ChatClient，目的是把三件事收敛到一处：</p>
 * <ol>
 *   <li>超时与失败统一转成业务异常（502 / 503 / 504），不让底层 HTTP 异常穿透成 500；</li>
 *   <li>每次调用记录 skill 名与耗时，为后续 Agent 执行追踪留出埋点；</li>
 *   <li>空响应视为上游数据不可用，避免脏内容流入结构化解析环节。</li>
 * </ol>
 *
 * <p>本类不做结构化解析，也不做业务校验：解析与校验分别属于 Skill 和业务层职责。</p>
 */
@Slf4j
@Component
public class AiChatClient {

    /**
     * ChatClient 构建后是线程安全的，可以复用；每次调用重新构建属于浪费。
     */
    private final ChatClient chatClient;

    public AiChatClient(ChatClient.Builder chatClientBuilder) {
        this.chatClient = chatClientBuilder.build();
    }

    /**
     * 执行一次同步对话调用
     *
     * @param skillName    调用方 Skill 名称，仅用于日志定位
     * @param systemPrompt 系统提示词（角色与输出约束）
     * @param userPrompt   用户提示词（本次具体输入）
     * @return 模型返回的文本内容，保证非空白
     * @throws BusinessException 502 返回内容为空；503 服务不可用或重试耗尽；504 调用超时
     */
    public String complete(String skillName, String systemPrompt, String userPrompt) {
        long start = System.currentTimeMillis();
        try {
            String content = chatClient.prompt()
                    .system(systemPrompt)
                    .user(userPrompt)
                    .call()
                    .content();

            if (content == null || content.isBlank()) {
                log.error("模型返回空内容: skill={}, 耗时={}ms", skillName, elapsed(start));
                throw new BusinessException(ErrorCode.AI_RESPONSE_INVALID);
            }

            log.info("模型调用成功: skill={}, 耗时={}ms, 输出长度={}",
                    skillName, elapsed(start), content.length());
            return content;
        } catch (BusinessException e) {
            throw e;
        } catch (ResourceAccessException e) {
            // 连接超时 / 读超时都归到这里，属于可预期的外部依赖问题
            log.error("模型调用超时: skill={}, 耗时={}ms", skillName, elapsed(start), e);
            throw new BusinessException(ErrorCode.GATEWAY_TIMEOUT);
        } catch (NonTransientAiException | TransientAiException e) {
            // 401/403 这类配置或鉴权问题不会因重试恢复；瞬时异常重试耗尽后也会落到这里
            log.error("模型调用失败: skill={}, 耗时={}ms", skillName, elapsed(start), e);
            throw new BusinessException(ErrorCode.AI_SERVICE_UNAVAILABLE);
        } catch (RuntimeException e) {
            log.error("模型调用异常: skill={}, 耗时={}ms", skillName, elapsed(start), e);
            throw new BusinessException(ErrorCode.AI_SERVICE_UNAVAILABLE);
        }
    }

    private long elapsed(long start) {
        return System.currentTimeMillis() - start;
    }
}
