package com.tripmate;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.tripmate.auth.JwtService;
import com.tripmate.entity.Attraction;
import com.tripmate.entity.ItineraryVersion;
import com.tripmate.entity.PlanningRevision;
import com.tripmate.entity.PlanningSession;
import com.tripmate.entity.TravelPlan;
import com.tripmate.entity.User;
import com.tripmate.mapper.AttractionMapper;
import com.tripmate.mapper.ItineraryAttractionMapper;
import com.tripmate.mapper.ItineraryDayMapper;
import com.tripmate.mapper.ItineraryVersionMapper;
import com.tripmate.mapper.PlanningRevisionMapper;
import com.tripmate.mapper.PlanningSessionMapper;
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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 规划会话接口测试：会话开启、需求修订、草稿确认
 *
 * <p>重点验证四件事：会话与计划必须属于当前用户；需求快照与修订号按规则递增；
 * 草稿校验全部由 Java 确定性规则完成；确认成功后才产生正式版本并更新计划的当前版本。</p>
 */
@SpringBootTest
@ActiveProfiles("test")
class PlanningSessionControllerTest {

    private static final String BASE_URL = "/api/planning/sessions";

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
    private PlanningSessionMapper planningSessionMapper;

    @Autowired
    private PlanningRevisionMapper planningRevisionMapper;

    @Autowired
    private ItineraryVersionMapper itineraryVersionMapper;

    @Autowired
    private ItineraryDayMapper itineraryDayMapper;

    @Autowired
    private ItineraryAttractionMapper itineraryAttractionMapper;

    @Autowired
    private AttractionMapper attractionMapper;

    @Autowired
    private JwtService jwtService;

    private MockMvc mockMvc;

    private User userA;
    private User userB;
    private String tokenA;
    private String tokenB;
    private TravelPlan planA;
    private Attraction westLake;
    private Attraction lingyin;

    /**
     * 按子表到父表的顺序清理，避免环形外键（travel_plan ↔ itinerary_version）互相阻塞。
     */
    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .addFilters(springSecurityFilterChain)
                .build();

        itineraryAttractionMapper.delete(null);
        itineraryDayMapper.delete(null);
        itineraryVersionMapper.delete(null);
        planningRevisionMapper.delete(null);
        planningSessionMapper.delete(null);
        travelPlanMapper.delete(null);
        attractionMapper.delete(null);
        userMapper.delete(null);

        userA = insertUser("planning_user_a");
        userB = insertUser("planning_user_b");
        tokenA = jwtService.generateToken(userA.getId());
        tokenB = jwtService.generateToken(userB.getId());

        planA = insertPlan(userA.getId(), LocalDate.of(2026, 5, 1), LocalDate.of(2026, 5, 3));
        westLake = insertAttraction("西湖", "B000A7ABC1");
        lingyin = insertAttraction("灵隐寺", "B000A7ABC2");
    }

    // ==================== 会话 ====================

    @Test
    void start_withoutToken_shouldReturn401() throws Exception {
        mockMvc.perform(post(BASE_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(startBody(planA.getId(), "五一去杭州玩三天")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code", is(401)));
    }

    @Test
    void start_ownPlan_shouldCreateSessionWithInitialRevision() throws Exception {
        String response = mockMvc.perform(post(BASE_URL)
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(startBody(planA.getId(), "五一去杭州玩三天，预算三千")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code", is(0)))
                .andExpect(jsonPath("$.data.status", is("COLLECTING_REQUIREMENT")))
                .andExpect(jsonPath("$.data.latestRevisionNo", is(1)))
                .andExpect(jsonPath("$.data.originalRequirement.rawText", is("五一去杭州玩三天，预算三千")))
                .andExpect(jsonPath("$.data.currentRequirement.rawText", is("五一去杭州玩三天，预算三千")))
                .andReturn().getResponse().getContentAsString();

        long sessionId = objectMapper.readTree(response).path("data").path("id").asLong();
        PlanningSession session = planningSessionMapper.selectById(sessionId);
        assertNotNull(session);
        assertEquals(userA.getId(), session.getUserId(), "会话归属必须是当前登录用户");

        List<PlanningRevision> revisions = revisionsOf(sessionId);
        assertEquals(1, revisions.size(), "开启会话必须同时写入第 1 条修订记录");
        assertEquals("INITIAL", revisions.get(0).getChangeType());
        assertEquals(1, revisions.get(0).getRevisionNo());
    }

    @Test
    void start_otherUsersPlan_shouldReturn404() throws Exception {
        mockMvc.perform(post(BASE_URL)
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(startBody(planA.getId(), "蹭一下别人的计划")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code", is(404)));

        assertEquals(0L, planningSessionMapper.selectCount(null), "越权请求不得写入会话");
    }

    @Test
    void start_notExistPlan_shouldReturn404() throws Exception {
        mockMvc.perform(post(BASE_URL)
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(startBody(999999L, "计划不存在")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code", is(404)));
    }

    @Test
    void start_blankRequirement_shouldReturn400() throws Exception {
        mockMvc.perform(post(BASE_URL)
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(startBody(planA.getId(), "")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code", is(400)));

        assertEquals(0L, planningSessionMapper.selectCount(null));
    }

    @Test
    void detail_ownSession_shouldReturn200() throws Exception {
        long sessionId = startSession(tokenA, planA.getId(), "五一去杭州");

        mockMvc.perform(get(BASE_URL + "/" + sessionId)
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id", is((int) sessionId)))
                .andExpect(jsonPath("$.data.travelPlanId", is(planA.getId().intValue())));
    }

    @Test
    void detail_otherUsersSession_shouldReturn404() throws Exception {
        long sessionId = startSession(tokenA, planA.getId(), "五一去杭州");

        mockMvc.perform(get(BASE_URL + "/" + sessionId)
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code", is(404)))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    // ==================== 需求修订 ====================

    @Test
    void submitRequirement_shouldIncrementRevisionAndKeepOriginal() throws Exception {
        long sessionId = startSession(tokenA, planA.getId(), "五一去杭州玩三天");

        mockMvc.perform(put(BASE_URL + "/" + sessionId + "/requirement")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requirementBody("改成四天，预算降到两千")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.latestRevisionNo", is(2)))
                .andExpect(jsonPath("$.data.originalRequirement.rawText", is("五一去杭州玩三天")))
                .andExpect(jsonPath("$.data.currentRequirement.rawText", is("改成四天，预算降到两千")));

        List<PlanningRevision> revisions = revisionsOf(sessionId);
        assertEquals(2, revisions.size());
        assertEquals("ADJUSTMENT", revisions.get(1).getChangeType());
        assertEquals(2, revisions.get(1).getRevisionNo());

        PlanningSession session = planningSessionMapper.selectById(sessionId);
        assertEquals("五一去杭州玩三天", readRawText(session.getOriginalRequirement()), "原始需求不可被覆盖");
        assertEquals("改成四天，预算降到两千", readRawText(session.getCurrentRequirement()));
    }

    @Test
    void submitRequirement_otherUsersSession_shouldReturn404() throws Exception {
        long sessionId = startSession(tokenA, planA.getId(), "五一去杭州");

        mockMvc.perform(put(BASE_URL + "/" + sessionId + "/requirement")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requirementBody("越权修改")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code", is(404)));

        assertEquals(1, revisionsOf(sessionId).size(), "越权提交不得新增修订记录");
    }

    // ==================== 草稿确认 ====================

    @Test
    void confirm_withoutToken_shouldReturn401() throws Exception {
        mockMvc.perform(post(BASE_URL + "/1/confirm")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(threeDayDraft(westLake.getId(), lingyin.getId())))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void confirm_validDraft_shouldCreateVersion1AndMarkConfirmed() throws Exception {
        long sessionId = startSession(tokenA, planA.getId(), "五一去杭州玩三天");

        String response = mockMvc.perform(post(BASE_URL + "/" + sessionId + "/confirm")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(threeDayDraft(westLake.getId(), lingyin.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code", is(0)))
                .andExpect(jsonPath("$.data.versionNumber", is(1)))
                .andExpect(jsonPath("$.data.current", is(true)))
                .andExpect(jsonPath("$.data.changeReason", is("确认行程草稿生成 V1")))
                .andExpect(jsonPath("$.data.days", hasSize(3)))
                .andExpect(jsonPath("$.data.days[0].dayNumber", is(1)))
                .andExpect(jsonPath("$.data.days[0].travelDate", is("2026-05-01")))
                .andExpect(jsonPath("$.data.days[0].attractions", hasSize(2)))
                .andExpect(jsonPath("$.data.days[0].attractions[0].attractionName", is("西湖")))
                .andExpect(jsonPath("$.data.days[0].attractions[1].attractionName", is("灵隐寺")))
                .andReturn().getResponse().getContentAsString();

        long versionId = objectMapper.readTree(response).path("data").path("id").asLong();

        TravelPlan plan = travelPlanMapper.selectById(planA.getId());
        assertEquals(versionId, plan.getCurrentVersionId(), "确认后计划的当前版本必须指向新版本");
        assertEquals("CONFIRMED", planningSessionMapper.selectById(sessionId).getStatus());
        assertEquals(1L, itineraryVersionMapper.selectCount(null));
    }

    @Test
    void confirm_twice_shouldCreateVersion2AndMoveCurrent() throws Exception {
        long sessionId = startSession(tokenA, planA.getId(), "五一去杭州玩三天");
        long version1 = confirm(tokenA, sessionId, threeDayDraft(westLake.getId(), lingyin.getId()));

        String response = mockMvc.perform(post(BASE_URL + "/" + sessionId + "/confirm")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(threeDayDraftWithReason(westLake.getId(), lingyin.getId(), "第二天换成灵隐寺")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.versionNumber", is(2)))
                .andExpect(jsonPath("$.data.changeReason", is("第二天换成灵隐寺")))
                .andReturn().getResponse().getContentAsString();

        long version2 = objectMapper.readTree(response).path("data").path("id").asLong();
        assertNotNull(itineraryVersionMapper.selectById(version1), "历史版本必须保留");
        assertEquals(version2, travelPlanMapper.selectById(planA.getId()).getCurrentVersionId());
        assertEquals(2L, itineraryVersionMapper.selectCount(null));
    }

    @Test
    void confirm_emptyDays_shouldReturn400() throws Exception {
        long sessionId = startSession(tokenA, planA.getId(), "五一去杭州");

        mockMvc.perform(post(BASE_URL + "/" + sessionId + "/confirm")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"days\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code", is(400)));

        assertEquals(0L, itineraryVersionMapper.selectCount(null));
    }

    @Test
    void confirm_dayNumbersNotContinuous_shouldReturn400() throws Exception {
        long sessionId = startSession(tokenA, planA.getId(), "五一去杭州玩三天");
        String body = """
                {"days":[
                  {"dayNumber":1,"travelDate":"2026-05-01","attractions":[
                    {"attractionId":%d,"sortOrder":0,"arrivalTime":"09:00:00","visitDuration":120}]},
                  {"dayNumber":2,"travelDate":"2026-05-02","attractions":[
                    {"attractionId":%d,"sortOrder":0,"arrivalTime":"09:00:00","visitDuration":120}]},
                  {"dayNumber":4,"travelDate":"2026-05-03","attractions":[
                    {"attractionId":%d,"sortOrder":0,"arrivalTime":"09:00:00","visitDuration":120}]}
                ]}
                """.formatted(westLake.getId(), lingyin.getId(), westLake.getId());

        assertConfirmRejected(sessionId, body);
    }

    @Test
    void confirm_dayCountMismatchPlanDates_shouldReturn400() throws Exception {
        long sessionId = startSession(tokenA, planA.getId(), "五一去杭州玩三天");
        String body = """
                {"days":[
                  {"dayNumber":1,"travelDate":"2026-05-01","attractions":[
                    {"attractionId":%d,"sortOrder":0,"arrivalTime":"09:00:00","visitDuration":120}]},
                  {"dayNumber":2,"travelDate":"2026-05-02","attractions":[
                    {"attractionId":%d,"sortOrder":0,"arrivalTime":"09:00:00","visitDuration":120}]}
                ]}
                """.formatted(westLake.getId(), lingyin.getId());

        assertConfirmRejected(sessionId, body);
    }

    /**
     * 天数够但日期错位：第 2 天写成 05-04，必须拦下，否则行程和计划日期脱节。
     */
    @Test
    void confirm_dateNotMatchDayNumber_shouldReturn400() throws Exception {
        long sessionId = startSession(tokenA, planA.getId(), "五一去杭州玩三天");
        String body = """
                {"days":[
                  {"dayNumber":1,"travelDate":"2026-05-01","attractions":[
                    {"attractionId":%d,"sortOrder":0,"arrivalTime":"09:00:00","visitDuration":120}]},
                  {"dayNumber":2,"travelDate":"2026-05-04","attractions":[
                    {"attractionId":%d,"sortOrder":0,"arrivalTime":"09:00:00","visitDuration":120}]},
                  {"dayNumber":3,"travelDate":"2026-05-03","attractions":[
                    {"attractionId":%d,"sortOrder":0,"arrivalTime":"09:00:00","visitDuration":120}]}
                ]}
                """.formatted(westLake.getId(), lingyin.getId(), westLake.getId());

        assertConfirmRejected(sessionId, body);
    }

    /**
     * AI 幻觉防线：景点 ID 不在 attraction 表中必须拒绝，不能把不存在的景点写进正式版本。
     */
    @Test
    void confirm_attractionNotExist_shouldReturn400() throws Exception {
        long sessionId = startSession(tokenA, planA.getId(), "五一去杭州玩三天");
        assertConfirmRejected(sessionId, threeDayDraft(999999L, lingyin.getId()));
    }

    @Test
    void confirm_duplicateSortOrderInSameDay_shouldReturn400() throws Exception {
        long sessionId = startSession(tokenA, planA.getId(), "五一去杭州玩三天");
        String body = """
                {"days":[
                  {"dayNumber":1,"travelDate":"2026-05-01","attractions":[
                    {"attractionId":%d,"sortOrder":0,"arrivalTime":"09:00:00","visitDuration":120},
                    {"attractionId":%d,"sortOrder":0,"arrivalTime":"14:00:00","visitDuration":90}]},
                  {"dayNumber":2,"travelDate":"2026-05-02","attractions":[
                    {"attractionId":%d,"sortOrder":0,"arrivalTime":"09:00:00","visitDuration":120}]},
                  {"dayNumber":3,"travelDate":"2026-05-03","attractions":[
                    {"attractionId":%d,"sortOrder":0,"arrivalTime":"09:00:00","visitDuration":120}]}
                ]}
                """.formatted(westLake.getId(), lingyin.getId(), westLake.getId(), lingyin.getId());

        assertConfirmRejected(sessionId, body);
    }

    /**
     * 计划还没定日期时无法确认行程：日期是行程的锚点，不能由草稿自行决定。
     */
    @Test
    void confirm_planWithoutDates_shouldReturn400() throws Exception {
        TravelPlan undated = insertPlan(userA.getId(), null, null);
        long sessionId = startSession(tokenA, undated.getId(), "还不知道哪天去");

        assertConfirmRejected(sessionId, threeDayDraft(westLake.getId(), lingyin.getId()));
    }

    /**
     * 单日景点排序允许跨天重复，只是同一天内不能重复。
     */
    @Test
    void confirm_sameSortOrderAcrossDays_shouldSucceed() throws Exception {
        long sessionId = startSession(tokenA, planA.getId(), "五一去杭州玩三天");

        mockMvc.perform(post(BASE_URL + "/" + sessionId + "/confirm")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(threeDayDraft(westLake.getId(), lingyin.getId())))
                .andExpect(status().isOk());
    }

    @Test
    void confirm_otherUsersSession_shouldReturn404() throws Exception {
        long sessionId = startSession(tokenA, planA.getId(), "五一去杭州玩三天");

        mockMvc.perform(post(BASE_URL + "/" + sessionId + "/confirm")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(threeDayDraft(westLake.getId(), lingyin.getId())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code", is(404)));

        assertEquals(0L, itineraryVersionMapper.selectCount(null), "越权确认不得产生版本");
        assertNull(travelPlanMapper.selectById(planA.getId()).getCurrentVersionId());
    }

    // ==================== 辅助方法 ====================

    /**
     * 校验失败的统一断言：400 + 不产生任何版本、不更新计划当前版本。
     */
    private void assertConfirmRejected(long sessionId, String body) throws Exception {
        mockMvc.perform(post(BASE_URL + "/" + sessionId + "/confirm")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code", is(400)));

        assertEquals(0L, itineraryVersionMapper.selectCount(null), "校验失败不得写入版本");
        assertNull(travelPlanMapper.selectById(planA.getId()).getCurrentVersionId(), "校验失败不得更新当前版本");
    }

    private long startSession(String token, long planId, String rawRequirement) throws Exception {
        String response = mockMvc.perform(post(BASE_URL)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(startBody(planId, rawRequirement)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        return objectMapper.readTree(response).path("data").path("id").asLong();
    }

    private long confirm(String token, long sessionId, String body) throws Exception {
        String response = mockMvc.perform(post(BASE_URL + "/" + sessionId + "/confirm")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        return objectMapper.readTree(response).path("data").path("id").asLong();
    }

    private String startBody(long planId, String rawRequirement) {
        return """
                {"travelPlanId":%d,"rawRequirement":"%s"}
                """.formatted(planId, rawRequirement);
    }

    private String requirementBody(String rawRequirement) {
        return """
                {"rawRequirement":"%s"}
                """.formatted(rawRequirement);
    }

    private String threeDayDraft(long attractionA, long attractionB) {
        return "{\"days\":" + threeDayDraftDays(attractionA, attractionB) + "}";
    }

    private String threeDayDraftWithReason(long attractionA, long attractionB, String changeReason) {
        return "{\"days\":" + threeDayDraftDays(attractionA, attractionB)
                + ",\"changeReason\":\"" + changeReason + "\"}";
    }

    private String threeDayDraftDays(long attractionA, long attractionB) {
        return """
                [
                  {"dayNumber":1,"travelDate":"2026-05-01","attractions":[
                    {"attractionId":%d,"sortOrder":0,"arrivalTime":"09:00:00","visitDuration":120,"notes":"上午"},
                    {"attractionId":%d,"sortOrder":1,"arrivalTime":"14:00:00","visitDuration":90}]},
                  {"dayNumber":2,"travelDate":"2026-05-02","attractions":[
                    {"attractionId":%d,"sortOrder":0,"arrivalTime":"10:00:00","visitDuration":120}]},
                  {"dayNumber":3,"travelDate":"2026-05-03","attractions":[
                    {"attractionId":%d,"sortOrder":0,"arrivalTime":"10:00:00","visitDuration":120}]}
                ]
                """.formatted(attractionA, attractionB, attractionA, attractionB);
    }

    private List<PlanningRevision> revisionsOf(long sessionId) {
        return planningRevisionMapper.selectList(
                new QueryWrapper<PlanningRevision>()
                        .eq("session_id", sessionId)
                        .orderByAsc("revision_no"));
    }

    private String readRawText(String requirementJson) {
        return objectMapper.readTree(requirementJson).path("rawText").asText();
    }

    private TravelPlan insertPlan(Long userId, LocalDate startDate, LocalDate endDate) {
        TravelPlan plan = new TravelPlan();
        plan.setUserId(userId);
        plan.setTitle("杭州三日");
        plan.setCity("杭州");
        plan.setStartDate(startDate);
        plan.setEndDate(endDate);
        plan.setNumDays(startDate == null ? null : (int) (endDate.toEpochDay() - startDate.toEpochDay()) + 1);
        plan.setCreatedAt(LocalDateTime.now());
        plan.setUpdatedAt(LocalDateTime.now());
        travelPlanMapper.insert(plan);
        return plan;
    }

    private Attraction insertAttraction(String name, String poiId) {
        Attraction attraction = new Attraction();
        attraction.setName(name);
        attraction.setCity("杭州");
        attraction.setAddress("杭州市西湖区");
        attraction.setLongitude(new BigDecimal("120.155070"));
        attraction.setLatitude(new BigDecimal("30.274085"));
        attraction.setProvider("amap");
        attraction.setProviderPoiId(poiId);
        attractionMapper.insert(attraction);
        return attraction;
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
