package com.tripmate;

import com.tripmate.ai.client.AiChatClient;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * DeepSeek 接入冒烟测试
 *
 * <p>使用 local profile 读取 application-local.yaml 里的真实 Key，同时把数据源强制指向 H2，
 * 因此不会碰本地 MySQL。Key 未配置（占位值）时自动跳过，保证离线环境 mvn test 仍全绿。</p>
 *
 * <p>运行：mvn test -Dtest=DeepSeekSmokeTest</p>
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:smoke;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.sql.init.mode=always",
        "spring.sql.init.schema-locations=classpath:db/schema.sql"
})
@ActiveProfiles("local")
class DeepSeekSmokeTest {

    @Autowired
    private AiChatClient aiChatClient;

    @Autowired
    private Environment environment;

    @Test
    void modelReturnsContent() {
        String apiKey = environment.getProperty("spring.ai.deepseek.api-key");
        Assumptions.assumeTrue(apiKey != null && !apiKey.isBlank() && !"not-configured".equals(apiKey),
                "未配置 DeepSeek API Key，跳过冒烟测试");

        String reply = aiChatClient.complete(
                "smoke",
                "你是一个严谨的中文助手，只回答被要求的内容，不要多余解释。",
                "只回复两个字：你好");

        assertNotNull(reply);
        assertFalse(reply.isBlank(), "模型返回内容不应为空");
    }
}
