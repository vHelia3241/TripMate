package com.tripmate;

import com.tripmate.auth.JwtService;
import com.tripmate.entity.Attraction;
import com.tripmate.entity.ItineraryAttraction;
import com.tripmate.entity.ItineraryDay;
import com.tripmate.entity.ItineraryVersion;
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
import java.time.LocalTime;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 行程版本接口测试：历史版本列表、详情与恢复
 *
 * <p>重点验证三件事：版本归属通过旅行计划间接校验，跨用户/跨计划一律 404；
 * 列表按版本号倒序并带天数统计与当前版本标记；恢复生成新版本而不是覆盖历史。</p>
 */
@SpringBootTest
@ActiveProfiles("test")
class ItineraryVersionControllerTest {

    private static final LocalDate PLAN_START = LocalDate.of(2026, 5, 1);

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

        userA = insertUser("version_user_a");
        userB = insertUser("version_user_b");
        tokenA = jwtService.generateToken(userA.getId());
        tokenB = jwtService.generateToken(userB.getId());

        planA = insertPlan(userA.getId());
        westLake = insertAttraction("西湖", "B000A7ABC1");
    }

    // ==================== 版本列表 ====================

    @Test
    void list_withoutToken_shouldReturn401() throws Exception {
        mockMvc.perform(get(versionsUrl(planA.getId())))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code", is(401)));
    }

    @Test
    void list_shouldOrderByVersionDescWithDayCountAndCurrentFlag() throws Exception {
        insertVersion(planA.getId(), null, 1, "初始计划", 1);
        ItineraryVersion current = insertVersion(planA.getId(), null, 2, "调整第二天", 3);
        setCurrentVersion(planA.getId(), current.getId());

        mockMvc.perform(get(versionsUrl(planA.getId()))
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total", is(2)))
                .andExpect(jsonPath("$.data.list", hasSize(2)))
                .andExpect(jsonPath("$.data.list[0].versionNumber", is(2)))
                .andExpect(jsonPath("$.data.list[0].current", is(true)))
                .andExpect(jsonPath("$.data.list[0].dayCount", is(3)))
                .andExpect(jsonPath("$.data.list[1].versionNumber", is(1)))
                .andExpect(jsonPath("$.data.list[1].current", is(false)))
                .andExpect(jsonPath("$.data.list[1].dayCount", is(1)));
    }

    @Test
    void list_otherUsersPlan_shouldReturn404() throws Exception {
        insertVersion(planA.getId(), null, 1, "初始计划", 2);

        mockMvc.perform(get(versionsUrl(planA.getId()))
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code", is(404)));
    }

    @Test
    void list_pageBeyondRange_shouldReturnEmptyListWithTotal() throws Exception {
        insertVersion(planA.getId(), null, 1, "初始计划", 2);

        mockMvc.perform(get(versionsUrl(planA.getId()))
                        .param("page", "9")
                        .param("size", "10")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.list", hasSize(0)))
                .andExpect(jsonPath("$.data.total", is(1)));
    }

    @Test
    void list_invalidPagination_shouldReturn400() throws Exception {
        mockMvc.perform(get(versionsUrl(planA.getId()))
                        .param("page", "0")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code", is(400)));

        mockMvc.perform(get(versionsUrl(planA.getId()))
                        .param("size", "101")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code", is(400)));
    }

    // ==================== 版本详情 ====================

    @Test
    void detail_shouldReturnDaysInOrderWithAttractionName() throws Exception {
        ItineraryVersion version = insertVersion(planA.getId(), null, 1, "初始计划", 3);

        mockMvc.perform(get(versionsUrl(planA.getId()) + "/" + version.getId())
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.versionNumber", is(1)))
                .andExpect(jsonPath("$.data.days", hasSize(3)))
                .andExpect(jsonPath("$.data.days[0].dayNumber", is(1)))
                .andExpect(jsonPath("$.data.days[2].dayNumber", is(3)))
                .andExpect(jsonPath("$.data.days[0].travelDate", is("2026-05-01")))
                .andExpect(jsonPath("$.data.days[0].attractions[0].attractionName", is("西湖")))
                .andExpect(jsonPath("$.data.days[0].attractions[0].sortOrder", is(0)));
    }

    @Test
    void detail_versionOfAnotherPlan_shouldReturn404() throws Exception {
        TravelPlan planB = insertPlan(userA.getId());
        ItineraryVersion versionOfPlanB = insertVersion(planB.getId(), null, 1, "另一个计划", 1);

        // 路径写 planA、版本写 planB：同一用户也必须拒绝，版本归属由计划限定
        mockMvc.perform(get(versionsUrl(planA.getId()) + "/" + versionOfPlanB.getId())
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code", is(404)));
    }

    @Test
    void detail_otherUsersPlan_shouldReturn404() throws Exception {
        ItineraryVersion version = insertVersion(planA.getId(), null, 1, "初始计划", 2);

        mockMvc.perform(get(versionsUrl(planA.getId()) + "/" + version.getId())
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code", is(404)));
    }

    @Test
    void detail_notExistVersion_shouldReturn404() throws Exception {
        mockMvc.perform(get(versionsUrl(planA.getId()) + "/999999")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code", is(404)));
    }

    // ==================== 版本恢复 ====================

    /**
     * 恢复 V1 时必须生成 V3，而不是覆盖 V2；默认变更原因记录恢复来源。
     */
    @Test
    void restore_shouldCreateNewVersionWithDefaultReason() throws Exception {
        ItineraryVersion version1 = insertVersion(planA.getId(), null, 1, "初始计划", 2);
        ItineraryVersion version2 = insertVersion(planA.getId(), null, 2, "调整第二天", 3);
        setCurrentVersion(planA.getId(), version2.getId());

        String response = mockMvc.perform(post(versionsUrl(planA.getId()) + "/" + version1.getId() + "/restore")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.versionNumber", is(3)))
                .andExpect(jsonPath("$.data.current", is(true)))
                .andExpect(jsonPath("$.data.changeReason", is("恢复自 V1")))
                .andExpect(jsonPath("$.data.days", hasSize(2)))
                .andExpect(jsonPath("$.data.days[0].attractions[0].attractionName", is("西湖")))
                .andReturn().getResponse().getContentAsString();

        long newVersionId = objectMapper.readTree(response).path("data").path("id").asLong();
        ItineraryVersion restored = itineraryVersionMapper.selectById(newVersionId);
        assertNotNull(restored);
        assertNull(restored.getSourceSessionId(), "手工恢复的版本不关联规划会话");
        assertEquals(newVersionId, travelPlanMapper.selectById(planA.getId()).getCurrentVersionId());

        assertNotNull(itineraryVersionMapper.selectById(version1.getId()), "被恢复的历史版本必须保留");
        assertNotNull(itineraryVersionMapper.selectById(version2.getId()), "被覆盖的当前版本也必须保留");
        assertEquals(3L, itineraryVersionMapper.selectCount(null), "恢复只能新增版本，不能删除历史");
    }

    @Test
    void restore_withCustomReason_shouldUseProvidedReason() throws Exception {
        ItineraryVersion version1 = insertVersion(planA.getId(), null, 1, "初始计划", 2);

        mockMvc.perform(post(versionsUrl(planA.getId()) + "/" + version1.getId() + "/restore")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"changeReason\":\"回到最初的方案\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.versionNumber", is(2)))
                .andExpect(jsonPath("$.data.changeReason", is("回到最初的方案")));
    }

    @Test
    void restore_otherUsersPlan_shouldReturn404() throws Exception {
        ItineraryVersion version1 = insertVersion(planA.getId(), null, 1, "初始计划", 2);

        mockMvc.perform(post(versionsUrl(planA.getId()) + "/" + version1.getId() + "/restore")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code", is(404)));

        assertEquals(1L, itineraryVersionMapper.selectCount(null), "越权恢复不得生成新版本");
        assertNull(travelPlanMapper.selectById(planA.getId()).getCurrentVersionId());
    }

    @Test
    void restore_notExistVersion_shouldReturn404() throws Exception {
        insertVersion(planA.getId(), null, 1, "初始计划", 2);

        mockMvc.perform(post(versionsUrl(planA.getId()) + "/999999/restore")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code", is(404)));

        assertEquals(1L, itineraryVersionMapper.selectCount(null));
    }

    // ==================== 辅助方法 ====================

    private String versionsUrl(long planId) {
        return "/api/travel-plans/" + planId + "/versions";
    }

    /**
     * 直接按服务端确认后的数据结构造版本：每个版本 dayCount 天，每天 1 个景点。
     */
    private ItineraryVersion insertVersion(long planId, Long sourceSessionId, int versionNumber,
                                           String changeReason, int dayCount) {
        ItineraryVersion version = new ItineraryVersion();
        version.setTravelPlanId(planId);
        version.setSourceSessionId(sourceSessionId);
        version.setChangeReason(changeReason);
        version.setVersionNumber(versionNumber);
        version.setCreatedAt(LocalDateTime.now());
        itineraryVersionMapper.insert(version);

        for (int dayNumber = 1; dayNumber <= dayCount; dayNumber++) {
            ItineraryDay day = new ItineraryDay();
            day.setVersionId(version.getId());
            day.setDayNumber(dayNumber);
            day.setTravelDate(PLAN_START.plusDays(dayNumber - 1L));
            itineraryDayMapper.insert(day);

            ItineraryAttraction attraction = new ItineraryAttraction();
            attraction.setDayId(day.getId());
            attraction.setAttractionId(westLake.getId());
            attraction.setSortOrder(0);
            attraction.setArrivalTime(LocalTime.of(9, 0));
            attraction.setVisitDuration(120);
            attraction.setNotes("上午");
            itineraryAttractionMapper.insert(attraction);
        }
        return version;
    }

    private void setCurrentVersion(long planId, long versionId) {
        TravelPlan plan = travelPlanMapper.selectById(planId);
        plan.setCurrentVersionId(versionId);
        plan.setUpdatedAt(LocalDateTime.now());
        travelPlanMapper.updateById(plan);
    }

    private TravelPlan insertPlan(Long userId) {
        TravelPlan plan = new TravelPlan();
        plan.setUserId(userId);
        plan.setTitle("杭州三日");
        plan.setCity("杭州");
        plan.setStartDate(PLAN_START);
        plan.setEndDate(PLAN_START.plusDays(2));
        plan.setNumDays(3);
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
