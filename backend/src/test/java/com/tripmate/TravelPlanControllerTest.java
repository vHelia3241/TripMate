package com.tripmate;

import com.tripmate.auth.JwtService;
import com.tripmate.entity.TravelPlan;
import com.tripmate.entity.User;
import com.tripmate.mapper.TravelPlanMapper;
import com.tripmate.mapper.UserMapper;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.List;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 旅行计划接口测试
 *
 * <p>重点验证三件事：未认证必须 401；计划归属一律取登录用户而非请求体；
 * 访问他人的计划必须返回 404 而不是把数据吐出来。</p>
 */
@SpringBootTest
@ActiveProfiles("test")
class TravelPlanControllerTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    @Qualifier("springSecurityFilterChain")
    private Filter springSecurityFilterChain;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private TravelPlanMapper travelPlanMapper;

    @Autowired
    private JwtService jwtService;

    private MockMvc mockMvc;

    private static final String UPDATE_BODY = """
            {"title":"新标题","city":"苏州","startDate":"2026-06-01","endDate":"2026-06-05","totalBudget":2000.00}
            """;

    private User userA;
    private User userB;
    private String tokenA;
    private String tokenB;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .addFilters(springSecurityFilterChain)
                .build();

        travelPlanMapper.delete(null);
        userMapper.delete(null);

        userA = insertUser("travel_user_a");
        userB = insertUser("travel_user_b");
        tokenA = jwtService.generateToken(userA.getId());
        tokenB = jwtService.generateToken(userB.getId());
    }

    @Test
    void list_withoutToken_shouldReturn401() throws Exception {
        mockMvc.perform(get("/api/travel-plans"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code", is(401)));
    }

    @Test
    void create_withoutToken_shouldReturn401() throws Exception {
        mockMvc.perform(post("/api/travel-plans")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validBody("未认证计划")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void detail_withoutToken_shouldReturn401() throws Exception {
        mockMvc.perform(get("/api/travel-plans/1"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code", is(401)));
    }

    @Test
    void update_withoutToken_shouldReturn401() throws Exception {
        mockMvc.perform(put("/api/travel-plans/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(UPDATE_BODY))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code", is(401)));
    }

    @Test
    void delete_withoutToken_shouldReturn401() throws Exception {
        mockMvc.perform(delete("/api/travel-plans/1"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code", is(401)));
    }

    /**
     * 请求体里故意塞入 userB 的 userId，服务端必须忽略，归属仍为当前登录用户。
     */
    @Test
    void create_shouldIgnoreUserIdFromRequestBody() throws Exception {
        String body = """
                {"title":"杭州三日","city":"杭州","startDate":"2026-05-01","endDate":"2026-05-03",
                 "totalBudget":1500.00,"userId":%d}
                """.formatted(userB.getId());

        mockMvc.perform(post("/api/travel-plans")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code", is(0)))
                .andExpect(jsonPath("$.data.title", is("杭州三日")))
                .andExpect(jsonPath("$.data.id").exists());

        List<TravelPlan> saved = travelPlanMapper.selectList(null);
        assertEquals(1, saved.size());
        assertEquals(userA.getId(), saved.get(0).getUserId(), "计划归属必须是当前登录用户，而不是请求体里的 userId");
    }

    @Test
    void list_shouldOnlyContainOwnPlans() throws Exception {
        createPlan(tokenA, "A的计划");
        createPlan(tokenB, "B的计划");

        mockMvc.perform(get("/api/travel-plans")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.list", hasSize(1)))
                .andExpect(jsonPath("$.data.total", is(1)))
                .andExpect(jsonPath("$.data.list[0].title", is("A的计划")));
    }

    @Test
    void detail_ownPlan_shouldReturn200() throws Exception {
        long planId = createPlan(tokenA, "A的计划");

        mockMvc.perform(get("/api/travel-plans/" + planId)
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id", is((int) planId)))
                .andExpect(jsonPath("$.data.title", is("A的计划")));
    }

    /**
     * 横向越权核心用例：B 拿着自己的合法令牌访问 A 的计划，必须 404 且不返回任何计划内容。
     */
    @Test
    void detail_otherUsersPlan_shouldReturn404() throws Exception {
        long planId = createPlan(tokenA, "A的私密计划");

        mockMvc.perform(get("/api/travel-plans/" + planId)
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code", is(404)))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    void detail_notExist_shouldReturn404() throws Exception {
        mockMvc.perform(get("/api/travel-plans/999999")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code", is(404)));
    }

    /**
     * 路径参数类型不合法是调用方错误，应返回 400，而不是被兜底成 500。
     */
    @Test
    void detail_nonNumericId_shouldReturn400() throws Exception {
        mockMvc.perform(get("/api/travel-plans/abc")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code", is(400)));
    }

    @Test
    void create_blankTitle_shouldReturn400() throws Exception {
        String body = """
                {"title":"","city":"杭州","startDate":"2026-05-01","endDate":"2026-05-03","totalBudget":1500.00}
                """;

        mockMvc.perform(post("/api/travel-plans")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code", is(400)));
    }

    @Test
    void create_endDateBeforeStartDate_shouldReturn400() throws Exception {
        String body = """
                {"title":"倒序日期","city":"杭州","startDate":"2026-05-05","endDate":"2026-05-01","totalBudget":1500.00}
                """;

        mockMvc.perform(post("/api/travel-plans")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code", is(400)));
    }

    /**
     * 只知道玩几天、不知道具体日期：合法。库里 start/end 为 NULL，num_days 原样保留。
     */
    @Test
    void create_onlyNumDays_noDates_shouldSucceed() throws Exception {
        String body = """
                {"title":"成都玩五天","city":"成都","numDays":5}
                """;

        mockMvc.perform(post("/api/travel-plans")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code", is(0)))
                .andExpect(jsonPath("$.data.numDays", is(5)))
                .andExpect(jsonPath("$.data.startDate").doesNotExist())
                .andExpect(jsonPath("$.data.endDate").doesNotExist());

        TravelPlan saved = travelPlanMapper.selectList(null).get(0);
        assertNull(saved.getStartDate(), "未确定日期时开始日期应为 NULL");
        assertNull(saved.getEndDate(), "未确定日期时结束日期应为 NULL");
        assertEquals(5, saved.getNumDays(), "只传天数时应原样保留 numDays");
    }

    /**
     * 日期与天数都没给：完全待定，也合法，三者都存 NULL。
     */
    @Test
    void create_noDatesNoNumDays_shouldSucceed() throws Exception {
        String body = """
                {"title":"想去成都","city":"成都"}
                """;

        mockMvc.perform(post("/api/travel-plans")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code", is(0)));

        TravelPlan saved = travelPlanMapper.selectList(null).get(0);
        assertNull(saved.getStartDate());
        assertNull(saved.getEndDate());
        assertNull(saved.getNumDays());
    }

    /**
     * 只给开始日期不给结束日期（或反过来）：不允许，必须给一对，且不能落库。
     */
    @Test
    void create_onlyStartDate_noEnd_shouldReturn400() throws Exception {
        String body = """
                {"title":"单边日期","city":"成都","startDate":"2026-05-01"}
                """;

        mockMvc.perform(post("/api/travel-plans")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code", is(400)));

        assertEquals(0L, travelPlanMapper.selectCount(null), "非法请求不应写入任何数据");
    }

    /**
     * 起止日期已确定时，numDays 由服务端按 end-start+1 回填，忽略客户端传值。
     * 2026-05-01 ~ 2026-05-05 共 5 天，即使客户端传 99 也必须存 5。
     */
    @Test
    void create_bothDates_shouldBackfillNumDaysAndIgnoreClientValue() throws Exception {
        String body = """
                {"title":"成都五日","city":"成都","startDate":"2026-05-01","endDate":"2026-05-05","numDays":99}
                """;

        mockMvc.perform(post("/api/travel-plans")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code", is(0)))
                .andExpect(jsonPath("$.data.numDays", is(5)));

        TravelPlan saved = travelPlanMapper.selectList(null).get(0);
        assertEquals(5, saved.getNumDays(), "有日期时 numDays 必须按 end-start+1 回填，不能信客户端");
    }

    /**
     * numDays 字段级约束：小于 1 直接 400（DTO @Min 注解兜底，不进 Service）。
     */
    @Test
    void create_numDaysZero_shouldReturn400() throws Exception {
        String body = """
                {"title":"零天","city":"成都","numDays":0}
                """;

        mockMvc.perform(post("/api/travel-plans")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code", is(400)));
    }

    /**
     * 预算允许为空：用户不确定花多少时，不应被迫编一个数字。
     * 库里必须存 NULL，而不是 0——0 会被后续 AI 误解为"零预算"。
     */
    @Test
    void create_withoutBudget_shouldSucceedWithNullBudget() throws Exception {
        String body = """
                {"title":"预算待定","city":"杭州","startDate":"2026-05-01","endDate":"2026-05-03"}
                """;

        mockMvc.perform(post("/api/travel-plans")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code", is(0)))
                .andExpect(jsonPath("$.data.title", is("预算待定")))
                .andExpect(jsonPath("$.data.totalBudget").doesNotExist());

        TravelPlan saved = travelPlanMapper.selectList(null).get(0);
        assertNull(saved.getTotalBudget(), "未填预算时数据库中应为 NULL，而不是 0");
    }

    @Test
    void list_defaultPagination_returnsTotalAndCurrentPage() throws Exception {
        createPlan(tokenA, "A计划1");
        createPlan(tokenA, "A计划2");

        mockMvc.perform(get("/api/travel-plans")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.list", hasSize(2)))
                .andExpect(jsonPath("$.data.total", is(2)))
                .andExpect(jsonPath("$.data.page", is(1)))
                .andExpect(jsonPath("$.data.size", is(10)));
    }

    @Test
    void list_pagination_splitsResultsInOrder() throws Exception {
        createPlan(tokenA, "旧计划");
        long latestId = createPlan(tokenA, "新计划");

        // 第一页 size=1：按创建时间倒序，应返回最新的一条
        mockMvc.perform(get("/api/travel-plans")
                        .param("page", "1")
                        .param("size", "1")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.list", hasSize(1)))
                .andExpect(jsonPath("$.data.total", is(2)))
                .andExpect(jsonPath("$.data.list[0].id", is((int) latestId)));

        // 第二页：应返回剩下的一条
        mockMvc.perform(get("/api/travel-plans")
                        .param("page", "2")
                        .param("size", "1")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.list", hasSize(1)))
                .andExpect(jsonPath("$.data.total", is(2)));
    }

    @Test
    void list_pageBeyondRange_returnsEmptyListWithCorrectTotal() throws Exception {
        createPlan(tokenA, "只有一条");

        mockMvc.perform(get("/api/travel-plans")
                        .param("page", "99")
                        .param("size", "1")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.list", hasSize(0)))
                .andExpect(jsonPath("$.data.total", is(1)));
    }

    @Test
    void list_invalidPage_shouldReturn400() throws Exception {
        mockMvc.perform(get("/api/travel-plans")
                        .param("page", "0")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code", is(400)));
    }

    @Test
    void list_sizeExceedsLimit_shouldReturn400() throws Exception {
        mockMvc.perform(get("/api/travel-plans")
                        .param("size", "101")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code", is(400)));
    }

    @Test
    void update_ownPlan_shouldReturnUpdatedData() throws Exception {
        long planId = createPlan(tokenA, "原标题");

        mockMvc.perform(put("/api/travel-plans/" + planId)
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(UPDATE_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code", is(0)))
                .andExpect(jsonPath("$.data.title", is("新标题")))
                .andExpect(jsonPath("$.data.city", is("苏州")));

        TravelPlan saved = travelPlanMapper.selectById(planId);
        assertNotNull(saved);
        assertEquals("新标题", saved.getTitle());
        assertEquals("苏州", saved.getCity());
    }

    /**
     * 越权更新：B 拿自己的令牌改 A 的计划，必须 404 且数据保持原样。
     */
    @Test
    void update_otherUsersPlan_shouldReturn404_andKeepOriginal() throws Exception {
        long planId = createPlan(tokenA, "A的原标题");

        mockMvc.perform(put("/api/travel-plans/" + planId)
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(UPDATE_BODY))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code", is(404)));

        TravelPlan saved = travelPlanMapper.selectById(planId);
        assertNotNull(saved);
        assertEquals("A的原标题", saved.getTitle(), "越权更新不能改动他人数据");
    }

    @Test
    void update_notExist_shouldReturn404() throws Exception {
        mockMvc.perform(put("/api/travel-plans/999999")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(UPDATE_BODY))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code", is(404)));
    }

    @Test
    void update_endDateBeforeStartDate_shouldReturn400() throws Exception {
        long planId = createPlan(tokenA, "原标题");
        String badBody = """
                {"title":"倒序日期","city":"苏州","startDate":"2026-06-05","endDate":"2026-06-01","totalBudget":2000.00}
                """;

        mockMvc.perform(put("/api/travel-plans/" + planId)
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(badBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code", is(400)));

        assertEquals("原标题", travelPlanMapper.selectById(planId).getTitle());
    }

    /**
     * 更新时同样只给单边日期：必须 400，且原数据保持不变。
     */
    @Test
    void update_onlyStartDate_shouldReturn400_andKeepData() throws Exception {
        long planId = createPlan(tokenA, "原标题");
        String badBody = """
                {"title":"单边日期","city":"苏州","startDate":"2026-06-01"}
                """;

        mockMvc.perform(put("/api/travel-plans/" + planId)
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(badBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code", is(400)));

        assertEquals("原标题", travelPlanMapper.selectById(planId).getTitle());
    }

    /**
     * 更新时给出成对日期：numDays 由服务端按 end-start+1 回填，忽略客户端传值。
     */
    @Test
    void update_bothDates_shouldBackfillNumDays() throws Exception {
        long planId = createPlan(tokenA, "原标题");
        String body = """
                {"title":"改期","city":"苏州","startDate":"2026-07-01","endDate":"2026-07-03","numDays":99}
                """;

        mockMvc.perform(put("/api/travel-plans/" + planId)
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.numDays", is(3)));

        assertEquals(3, travelPlanMapper.selectById(planId).getNumDays());
    }

    /**
     * PUT 是全量替换：请求里不传预算，库里的旧预算必须被清空，而不是被静默保留。
     * 这依赖实体 totalBudget 上的 updateStrategy = ALWAYS，否则 MP 会跳过 null 字段。
     */
    @Test
    void update_withoutBudget_shouldClearStoredBudget() throws Exception {
        long planId = createPlan(tokenA, "原标题");
        String body = """
                {"title":"预算待定","city":"苏州","startDate":"2026-07-01","endDate":"2026-07-03"}
                """;

        mockMvc.perform(put("/api/travel-plans/" + planId)
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalBudget").doesNotExist());

        assertNull(travelPlanMapper.selectById(planId).getTotalBudget(), "不传预算时应清空为 NULL");
    }

    /**
     * PUT 全量替换下，不传日期与天数表示"改回待定"，三者都必须被清空。
     */
    @Test
    void update_withoutDatesAndNumDays_shouldClearStoredValue() throws Exception {
        long planId = createPlan(tokenA, "原标题");
        String body = """
                {"title":"日期待定","city":"苏州"}
                """;

        mockMvc.perform(put("/api/travel-plans/" + planId)
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.startDate").doesNotExist())
                .andExpect(jsonPath("$.data.endDate").doesNotExist())
                .andExpect(jsonPath("$.data.numDays").doesNotExist());

        TravelPlan saved = travelPlanMapper.selectById(planId);
        assertNull(saved.getStartDate());
        assertNull(saved.getEndDate());
        assertNull(saved.getNumDays());
    }

    /**
     * 更新请求体里塞 userId 也不能改变归属：DTO 没有该字段，服务端更新条件只认登录用户。
     */
    @Test
    void update_shouldIgnoreUserIdInRequestBody() throws Exception {
        long planId = createPlan(tokenA, "原标题");
        String body = """
                {"title":"改标题","city":"苏州","startDate":"2026-07-01","endDate":"2026-07-03","userId":%d}
                """.formatted(userB.getId());

        mockMvc.perform(put("/api/travel-plans/" + planId)
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk());

        assertEquals(userA.getId(), travelPlanMapper.selectById(planId).getUserId(), "计划归属不可通过更新请求变更");
    }

    @Test
    void delete_ownPlan_shouldRemoveFromDb() throws Exception {
        long planId = createPlan(tokenA, "待删除");

        mockMvc.perform(delete("/api/travel-plans/" + planId)
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code", is(0)));

        assertNull(travelPlanMapper.selectById(planId), "计划应已从数据库删除");
    }

    /**
     * 越权删除：B 删不掉 A 的计划，且数据必须还在。
     */
    @Test
    void delete_otherUsersPlan_shouldReturn404_andKeepData() throws Exception {
        long planId = createPlan(tokenA, "A的计划");

        mockMvc.perform(delete("/api/travel-plans/" + planId)
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code", is(404)));

        assertNotNull(travelPlanMapper.selectById(planId), "越权删除不能删掉他人数据");
    }

    @Test
    void delete_twice_shouldReturn404OnSecondCall() throws Exception {
        long planId = createPlan(tokenA, "只删一次");

        mockMvc.perform(delete("/api/travel-plans/" + planId)
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/travel-plans/" + planId)
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code", is(404)));
    }

    private String validBody(String title) {
        return """
                {"title":"%s","city":"杭州","startDate":"2026-05-01","endDate":"2026-05-03","totalBudget":1500.00}
                """.formatted(title);
    }

    private long createPlan(String token, String title) throws Exception {
        String response = mockMvc.perform(post("/api/travel-plans")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validBody(title)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        return objectMapper.readTree(response).path("data").path("id").asLong();
    }

    private User insertUser(String username) {
        User user = new User();
        user.setUsername(username);
        user.setPassword("$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy");
        user.setCreatedAt(LocalDateTime.now());
        userMapper.insert(user);
        return user;
    }
}
