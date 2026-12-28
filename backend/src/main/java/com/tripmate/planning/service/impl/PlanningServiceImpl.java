package com.tripmate.planning.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.tripmate.common.exception.BusinessException;
import com.tripmate.common.exception.ErrorCode;
import com.tripmate.entity.Attraction;
import com.tripmate.entity.ItineraryAttraction;
import com.tripmate.entity.ItineraryDay;
import com.tripmate.entity.ItineraryVersion;
import com.tripmate.entity.PlanningRevision;
import com.tripmate.entity.PlanningSession;
import com.tripmate.entity.TravelPlan;
import com.tripmate.mapper.AttractionMapper;
import com.tripmate.mapper.ItineraryAttractionMapper;
import com.tripmate.mapper.ItineraryDayMapper;
import com.tripmate.mapper.ItineraryVersionMapper;
import com.tripmate.mapper.PlanningRevisionMapper;
import com.tripmate.mapper.PlanningSessionMapper;
import com.tripmate.mapper.TravelPlanMapper;
import com.tripmate.planning.dto.*;
import com.tripmate.planning.enums.PlanningChangeType;
import com.tripmate.planning.enums.PlanningSessionStatus;
import com.tripmate.planning.service.PlanningService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 规划会话业务实现
 *
 * <p>核心逻辑待实现，实现时的强约束：</p>
 * <ol>
 *   <li>所有查询必须带 user_id 条件；会话/计划不属于当前用户时统一抛 404，而不是 403；</li>
 *   <li>需求快照用 {@link ObjectMapper} 序列化为 JSON 文本写入 TEXT 列；</li>
 *   <li>修订号、版本号的"取最大值 +1"必须在事务内完成，并依赖唯一索引兜底并发；</li>
 *   <li>AI 调用不得放在数据库事务内。</li>
 * </ol>
 */
@Service
@RequiredArgsConstructor
public class PlanningServiceImpl implements PlanningService {

    private final ObjectMapper objectMapper;
    private final PlanningRevisionMapper planningRevisionMapper;
    private final ItineraryVersionMapper itineraryVersionMapper;
    private final AttractionMapper attractionMapper;
    private final PlanningSessionMapper planningSessionMapper;
    private final TravelPlanMapper travelPlanMapper;
    private final ItineraryDayMapper itineraryDayMapper;
    private final ItineraryAttractionMapper itineraryAttractionMapper;

    /**
     * 开启规划会话
     * @param userId  当前用户 ID
     * @param request 计划 ID 与自然语言需求
     * @return 开启的规划会话信息
     */
    @Transactional
    @Override
    public PlanningSessionResponse startSession(Long userId, StartPlanningSessionRequest request) {
        // 1. 校验 travelPlanId 属于 userId，否则 404(直接用数据库‘WHERE id = ? AND user_id = ?’，一次查询同时满足两个条件)
        TravelPlan travelPlan = travelPlanMapper.selectOne(
                new QueryWrapper<TravelPlan>()
                        .eq("id", request.getTravelPlanId())
                        .eq("user_id", userId)
        );
        if (travelPlan == null){
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        // 2. 插入 planning_session（status=COLLECTING_REQUIREMENT，需求快照序列化后写入）q
        // 把自然语言字符串塞进TravelRequirement的rawText字段
        TravelRequirement initialRequirement = TravelRequirement.builder()
                .rawText(request.getRawRequirement())  // 只有 rawText 有值，其他都是 null
                .build();
        // 序列化整个对象（而不是裸String）
        String requirementSnapshot = serializeRequirement(initialRequirement);

        PlanningSession planningSession = new PlanningSession();

        planningSession.setUserId(userId);
        planningSession.setTravelPlanId(request.getTravelPlanId());
        planningSession.setStatus(PlanningSessionStatus.COLLECTING_REQUIREMENT.name());  // ← .name()
        planningSession.setOriginalRequirement(requirementSnapshot);
        planningSession.setCurrentRequirement(requirementSnapshot);
        planningSession.setCreatedAt(LocalDateTime.now());
        planningSession.setUpdatedAt(LocalDateTime.now());

        planningSessionMapper.insert(planningSession);

        // 3. 插入第 1 条 planning_revision（revisionNo=1，changeType=INITIAL）
        PlanningRevision planningRevision = new PlanningRevision();
        planningRevision.setSessionId(planningSession.getId());
        planningRevision.setRevisionNo(1);
        planningRevision.setChangeType(PlanningChangeType.INITIAL.name());
        planningRevision.setUserInput(request.getRawRequirement());
        planningRevision.setRequirementSnapshot(requirementSnapshot);
        planningRevision.setCreatedAt(LocalDateTime.now());

        planningRevisionMapper.insert(planningRevision);

        // 4. 返回会话信息
        return toResponse(planningSession);
    }

    /**
     * 查询规划会话
     *
     * @param userId  当前用户 ID
     * @param sessionId 会话 ID
     * @return 规划会话信息
     */
    @Override
    public PlanningSessionResponse getSession(Long userId, Long sessionId) {
        // TODO 待实现：
        // 1. 按 user_id + id 查询会话，查不到抛 404
        PlanningSession planningSession = planningSessionMapper.selectOne(
                new QueryWrapper<PlanningSession>()
                        .eq("user_id", userId)
                        .eq("id", sessionId)
        );
        if (planningSession == null){
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        // 2. 返回会话信息
        return toResponse(planningSession);
    }

    /**
     * 提交旅行需求
     *
     * @param userId  当前用户 ID
     * @param sessionId 会话 ID
     * @param request 需求信息
     * @return 更新后的会话信息
     */
    @Transactional
    @Override
    public PlanningSessionResponse submitRequirement(Long userId, Long sessionId, SubmitRequirementRequest request) {
        // 1. 校验会话归属，否则 404
        PlanningSession planningSession = planningSessionMapper.selectOne(
                new QueryWrapper<PlanningSession>()
                        .eq("id", sessionId)
                        .eq("user_id", userId));
        if (planningSession == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        // 序列化
        TravelRequirement initialRequirement = TravelRequirement.builder()
                .rawText(request.getRawRequirement())
                .build();
        String requirementSnapshot = serializeRequirement(initialRequirement);

        // 2. 事务内取会话内最大 revision_no + 1，插入 ADJUSTMENT 修订记录
        Integer newRevisionNo = latestRevisionNo(sessionId) + 1;

        PlanningRevision planningRevision = new PlanningRevision();

        planningRevision.setSessionId(sessionId);
        planningRevision.setRevisionNo(newRevisionNo);
        planningRevision.setChangeType(PlanningChangeType.ADJUSTMENT.name());
        planningRevision.setUserInput(request.getRawRequirement());
        planningRevision.setRequirementSnapshot(requirementSnapshot);
        planningRevision.setCreatedAt(LocalDateTime.now());
        planningRevisionMapper.insert(planningRevision);

        // 3. 更新会话 current_requirement 与 updated_at
        planningSession.setCurrentRequirement(requirementSnapshot);
        planningSession.setUpdatedAt(LocalDateTime.now());
        planningSessionMapper.updateById(planningSession);

        // 4. 返回会话信息
        return toResponse(planningSession);
    }

    /**
     * 确认行程草稿
     *
     * @param userId  当前用户 ID
     * @param sessionId 会话 ID
     * @param request 草稿信息
     * @return 确认后的行程版本信息
     */
    @Transactional
    @Override
    public ItineraryVersionResponse confirm(Long userId, Long sessionId, ConfirmItineraryRequest request) {
        // 1. 会话归属与关联计划归属：查询条件同时带 user_id，查不到统一 404
        PlanningSession planningSession = planningSessionMapper.selectOne(
                new QueryWrapper<PlanningSession>()
                        .eq("id", sessionId)
                        .eq("user_id", userId));
        if (planningSession == null || planningSession.getTravelPlanId() == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        TravelPlan travelPlan = travelPlanMapper.selectOne(
                new QueryWrapper<TravelPlan>()
                        .eq("id", planningSession.getTravelPlanId())
                        .eq("user_id", userId));
        if (travelPlan == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }

        // 2. 校验草稿：天数连续、日期与计划起止日期一致、景点存在、单日排序不重复
        List<ItineraryDayDraft> days = request.getDays();
        validateDayContinuity(days);
        validateDateRange(days, travelPlan);
        Map<Long, Attraction> attractions = validatePlacesExist(days);
        validateDailySort(days);

        // 3. 事务内生成版本号（计划内最大值 +1），写入版本、每日行程、景点明细
        int versionNumber = latestVersionNumber(travelPlan.getId()) + 1;

        String changeReason = request.getChangeReason();
        if (changeReason == null || changeReason.isBlank()) {
            changeReason = "确认行程草稿生成 V" + versionNumber;
        }

        ItineraryVersion itineraryVersion = new ItineraryVersion();
        itineraryVersion.setTravelPlanId(travelPlan.getId());
        itineraryVersion.setSourceSessionId(sessionId);
        itineraryVersion.setChangeReason(changeReason);
        itineraryVersion.setVersionNumber(versionNumber);
        itineraryVersion.setCreatedAt(LocalDateTime.now());
        itineraryVersionMapper.insert(itineraryVersion);

        // 草稿数据入库
        List<ItineraryDay> savedDays = new ArrayList<>();
        Map<Long, List<ItineraryAttraction>> attractionsByDayId = new LinkedHashMap<>();

        for (ItineraryDayDraft dayDraft : days.stream()
                .sorted(Comparator.comparing(ItineraryDayDraft::getDayNumber))
                .toList()) {
            ItineraryDay day = new ItineraryDay();
            day.setVersionId(itineraryVersion.getId());
            day.setDayNumber(dayDraft.getDayNumber());
            day.setTravelDate(dayDraft.getTravelDate());
            itineraryDayMapper.insert(day);
            savedDays.add(day);

            List<ItineraryAttraction> savedAttractions = new ArrayList<>();
            for (ItineraryAttractionDraft attractionDraft : dayDraft.getAttractions()) {
                ItineraryAttraction attraction = new ItineraryAttraction();
                attraction.setDayId(day.getId());
                attraction.setAttractionId(attractionDraft.getAttractionId());
                attraction.setSortOrder(attractionDraft.getSortOrder());
                attraction.setArrivalTime(attractionDraft.getArrivalTime());
                attraction.setVisitDuration(attractionDraft.getVisitDuration());
                attraction.setNotes(attractionDraft.getNotes());
                itineraryAttractionMapper.insert(attraction);
                savedAttractions.add(attraction);
            }
            attractionsByDayId.put(day.getId(), savedAttractions);
        }

        // 4. 更新 travel_plan.current_version_id 、规划会话状态为 CONFIRMED
        travelPlan.setCurrentVersionId(itineraryVersion.getId());
        travelPlanMapper.updateById(travelPlan);

        planningSession.setStatus(PlanningSessionStatus.CONFIRMED.name());
        planningSession.setUpdatedAt(LocalDateTime.now());
        planningSessionMapper.updateById(planningSession);

        // 5. 返回版本信息
        return toVersionResponse(itineraryVersion, savedDays, attractionsByDayId, attractions);
    }

    /**
     * 校验草稿的天数序号是否连续：N 天必须是 1, 2, 3, ..., N。
     */
    public void validateDayContinuity(List<ItineraryDayDraft> days) {
        if (days.isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST,
                    "行程草稿不能为空");
        }
        // 取序号：去重后再排序
        List<Integer> dayNumbers = days.stream()
                .map(ItineraryDayDraft::getDayNumber)  // 每个 day → 它的 dayNumber
                .sorted()
                .distinct()
                .toList();
        // 有重复 → 去重后数量变少
        if (dayNumbers.size() != days.size()) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST,
                    "行程天数序号存在重复，dayNumber 不能重复");
        }
        // N 个不重复的正整数，最小值是 1、最大值是 N → 必然是 1..N
        if (dayNumbers.get(0) != 1) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST,
                    "行程天数序号必须从 1 开始");
        }
        if (dayNumbers.get(dayNumbers.size() - 1) != days.size()) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST,
                    "行程天数序号不连续，应为 1 到 " + days.size());
        }
    }

    /* 判断日期与计划起止日期一致(对比日期) */
    public void validateDateRange(List<ItineraryDayDraft> days, TravelPlan travelPlan) {
        LocalDate startDate = travelPlan.getStartDate();
        LocalDate endDate = travelPlan.getEndDate();
        if (startDate == null || endDate == null) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST,
                    "旅行计划尚未设置起止日期");
        }
        if (endDate.isBefore(startDate)) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST,
                    "旅行计划的结束日期早于开始日期");
        }
        // 天数必须等于起止日期覆盖的自然日数量，防止中间跳天
        long expectedDays = ChronoUnit.DAYS.between(startDate, endDate) + 1;
        if (days.size() != expectedDays) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST,
                    "行程天数与计划起止日期不一致，应为 " + expectedDays + " 天");
        }
        // 校验第 n 天的日期是不是严格等于起始日期往后推 n-1 天，即 开始日期 + (dayNumber - 1)
        for (ItineraryDayDraft day : days) {
            LocalDate expectedDate = startDate.plusDays(day.getDayNumber() - 1L);
            if (!expectedDate.equals(day.getTravelDate())) {
                throw new BusinessException(ErrorCode.INVALID_REQUEST,
                        "第 " + day.getDayNumber() + " 天的日期应为 " + expectedDate);
            }
        }
    }

    /* 判断景点存在 (attractionId)，返回 id -> 景点，供装配响应复用 */
    public Map<Long, Attraction> validatePlacesExist(List<ItineraryDayDraft> days) {
        // 1. 从草稿中提取所有 attractionId
        List<Long> attractionIds = days.stream()
                .map(ItineraryDayDraft::getAttractions)  // 每个 day → 它的景点列表
                .flatMap(List::stream)                    // 把嵌套的 List 拍平
                .map(ItineraryAttractionDraft::getAttractionId)  // 每个景点 → 它的ID
                .distinct()
                .toList();
        if (attractionIds.isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST,
                    "行程草稿中没有景点");
        }

        // 2. 查这些 ID 在 attraction 表里是否真实存在【避免AI幻觉】
        //    SQL: SELECT * FROM attraction WHERE id IN (id1, id2, ...) —— 返回的一定是"这些 ID 中真实存在的景点"
        List<Attraction> existingAttractions = attractionMapper.selectBatchIds(attractionIds);

        // 3. 数量对不上 → 有不存在的景点
        if (existingAttractions.size() != attractionIds.size()) {
            // 找出哪些 ID 不存在，给出友好提示
            Set<Long> existingIds = existingAttractions.stream()
                    .map(Attraction::getId)
                    .collect(Collectors.toSet());

            List<Long> missingIds = attractionIds.stream()
                    .filter(id -> !existingIds.contains(id))
                    .toList();

            throw new BusinessException(ErrorCode.INVALID_REQUEST,
                    "以下景点不存在：" + missingIds);
        }
        return existingAttractions.stream()
                .collect(Collectors.toMap(Attraction::getId, attraction -> attraction));
    }

    /* 判断单日排序不重复(sortOrder)：只看同一天内部，跨天重复是合法的 */
    public void validateDailySort(List<ItineraryDayDraft> days) {
        for (ItineraryDayDraft day : days) {
            long distinctCount = day.getAttractions().stream()
                    .map(ItineraryAttractionDraft::getSortOrder)
                    .distinct()
                    .count();
            if (distinctCount != day.getAttractions().size()) {
                throw new BusinessException(ErrorCode.INVALID_REQUEST,
                        "第 " + day.getDayNumber() + " 天的景点排序存在重复");
            }
        }
    }

    /**
     * 把规划会话实体装配成响应 DTO：解析需求快照、查最新修订号。
     * 集中在一处，避免每个方法都手写 8 个字段的全参构造。
     */
    private PlanningSessionResponse toResponse(PlanningSession session) {
        return new PlanningSessionResponse(
                session.getId(),
                session.getTravelPlanId(),
                // 会话状态
                PlanningSessionStatus.valueOf(session.getStatus()),
                // 原始需求
                parseRequirement(session.getOriginalRequirement()),
                // 用于前端展示的结构需求快照
                parseRequirement(session.getCurrentRequirement()),
                // 最新修订号
                latestRevisionNo(session.getId()),
                session.getCreatedAt(),
                session.getUpdatedAt());
    }

    /**
     * 把正式版本实体装配成响应 DTO：每日行程按 dayNumber 组装，景点名称从校验时查到的结果取。
     */
    private ItineraryVersionResponse toVersionResponse(ItineraryVersion version,
                                                       List<ItineraryDay> days,
                                                       Map<Long, List<ItineraryAttraction>> attractionsByDayId,
                                                       Map<Long, Attraction> attractions) {
        List<ItineraryDayResponse> dayResponses = days.stream()
                .map(day -> new ItineraryDayResponse(
                        day.getId(),
                        day.getDayNumber(),
                        day.getTravelDate(),
                        attractionsByDayId.getOrDefault(day.getId(), List.of()).stream()
                                .map(attraction -> new ItineraryAttractionResponse(
                                        attraction.getId(),
                                        attraction.getAttractionId(),
                                        attractions.get(attraction.getAttractionId()) == null
                                                ? null
                                                : attractions.get(attraction.getAttractionId()).getName(),
                                        attraction.getSortOrder(),
                                        attraction.getArrivalTime(),
                                        attraction.getVisitDuration(),
                                        attraction.getNotes()))
                                .toList()))
                .toList();

        // 刚确认的版本就是计划当前使用的版本
        return new ItineraryVersionResponse(
                version.getId(),
                version.getTravelPlanId(),
                version.getVersionNumber(),
                version.getSourceSessionId(),
                version.getChangeReason(),
                true,
                dayResponses,
                version.getCreatedAt());
    }

    /**
     * 反序列化 TEXT 列里的 JSON 文本；快照损坏属于数据问题，按 500 处理。
     */
    private TravelRequirement parseRequirement(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(json, TravelRequirement.class);
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.INTERNAL_SERVER_ERROR, "需求快照解析失败");
        }
    }

    /**
     * 序列化结构化需求快照为 JSON 文本
     */
    private String serializeRequirement(TravelRequirement requirement) {
        try {
            return objectMapper.writeValueAsString(requirement);
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.INTERNAL_SERVER_ERROR, "需求快照序列化失败");
        }
    }

    /**
     * 取计划内最大 version_number；没有版本记录时返回 0。
     */
    private int latestVersionNumber(Long travelPlanId) {
        ItineraryVersion last = itineraryVersionMapper.selectOne(
                new QueryWrapper<ItineraryVersion>()
                        // 只查属于这个计划的版本记录
                        .eq("travel_plan_id", travelPlanId)
                        // 按版本号从大到小排
                        .orderByDesc("version_number")
                        // 只拿第一条（就是最新版本）
                        .last("LIMIT 1"));
        // 没查到 / 版本号为空 → 返回 0，否则返回查到的版本号
        return last == null || last.getVersionNumber() == null ? 0 : last.getVersionNumber();
    }

    /**
     * 取会话内最大 revision_no；没有修订记录时返回 0。
     */
    private int latestRevisionNo(Long sessionId) {
        PlanningRevision last = planningRevisionMapper.selectOne(
                new QueryWrapper<PlanningRevision>()
                        // 只查属于这个会话的修订记录
                        .eq("session_id", sessionId)
                        // 按修订号从大到小排
                        .orderByDesc("revision_no")
                        // 只拿第一条（就是最新修订）
                        .last("LIMIT 1"));
        // 没查到 / 修订号为空 → 返回 0，否则返回查到的修订号
        return last == null || last.getRevisionNo() == null ? 0 : last.getRevisionNo();
    }
}
