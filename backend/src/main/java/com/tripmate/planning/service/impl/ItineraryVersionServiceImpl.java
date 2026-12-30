package com.tripmate.planning.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tripmate.common.exception.BusinessException;
import com.tripmate.common.exception.ErrorCode;
import com.tripmate.common.result.PageResult;
import com.tripmate.entity.*;
import com.tripmate.mapper.AttractionMapper;
import com.tripmate.mapper.ItineraryAttractionMapper;
import com.tripmate.mapper.ItineraryDayMapper;
import com.tripmate.mapper.ItineraryVersionMapper;
import com.tripmate.mapper.TravelPlanMapper;
import com.tripmate.planning.dto.ItineraryAttractionResponse;
import com.tripmate.planning.dto.ItineraryDayResponse;
import com.tripmate.planning.dto.ItineraryVersionResponse;
import com.tripmate.planning.dto.ItineraryVersionSummaryResponse;
import com.tripmate.planning.dto.RestoreVersionRequest;
import com.tripmate.planning.service.ItineraryVersionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 版本查询与恢复业务实现
 *
 * <p>实现时的强约束：</p>
 * <ol>
 *   <li>先按 user_id + plan_id 校验计划归属，再按 plan_id + version_id 查版本，任一不满足抛 404；</li>
 *   <li>不要把"先查计划再查版本"拆成没有条件的两次查询，避免越权读取；</li>
 *   <li>恢复版本在事务内复制明细并生成新版本号，不得修改或删除历史版本。</li>
 * </ol>
 */
@Service
@RequiredArgsConstructor
public class ItineraryVersionServiceImpl implements ItineraryVersionService {

    private final ItineraryVersionMapper itineraryVersionMapper;
    private final ItineraryAttractionMapper itineraryAttractionMapper;
    private final ItineraryDayMapper itineraryDayMapper;
    private final TravelPlanMapper travelPlanMapper;
    private final AttractionMapper attractionMapper;

    /**
     * 查询计划下的版本列表
     *
     * @param userId 当前用户 ID
     * @param planId 计划 ID
     * @param page   页码，从 1 开始
     * @param size   每页条数
     * @return
     */
    @Override
    public PageResult<ItineraryVersionSummaryResponse> listByPlan(Long userId, Long planId, int page, int size) {
        // 先按 user_id + plan_id 校验计划归属
        TravelPlan travelPlan = travelPlanMapper.selectOne(
                new QueryWrapper<TravelPlan>()
                        .eq("id", planId)
                        .eq("user_id", userId)
        );
        if (travelPlan == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }

        // 分页查询版本列表，按版本号倒序
        IPage<ItineraryVersion> result = itineraryVersionMapper.selectPage(
                new Page<>(page, size),
                new QueryWrapper<ItineraryVersion>()
                        .eq("travel_plan_id", planId)
                        .orderByDesc("version_number")
        );

        // 拿到一个 每个版本对应天数 的映射表，用于后续组装版本列表
        // 取出当前页所有版本 id 列表
        List<Long> versionIds = result.getRecords().stream()
                .map(ItineraryVersion::getId)
                .toList();
        // 单表统计,批量统计本页各版本的行程天数并存入map，解决 N+1 查询
        Map<Long, Integer> dayCountMap = new HashMap<>();
        if (!versionIds.isEmpty()) {
            List<Map<String, Object>> rows = itineraryDayMapper.selectMaps(
                    new QueryWrapper<ItineraryDay>()
                            .select("version_id", "COUNT(*) AS cnt")
                            .in("version_id", versionIds)
                            .groupBy("version_id")
            );
            // 判断参数类型，强转存入
            for (Map<String, Object> row : rows) {
                Object id = row.get("version_id");
                Object cnt = row.get("cnt");
                if (id instanceof Number idNum && cnt instanceof Number cntNum) {
                    dayCountMap.put(idNum.longValue(), cntNum.intValue());
                }
            }
        }

        // 拿到 currentVersionId 用于标记当前版本
        Long currentVersionId = travelPlan.getCurrentVersionId();

        // 组装版本列表：dayCount 取自 itinerary_day 统计，current 与计划 current_version_id 比较
        List<ItineraryVersionSummaryResponse> summaries = toItineraryVersionSummaryResponse(result,currentVersionId,dayCountMap);

        return new PageResult<>(summaries, result.getTotal(), page, size);
    }

    /**
     * 组装版本列表
     *
     * @param result 分页结果
     * @param currentVersionId 版本 ID
     * @param dayCountMap 每个版本对应天数的映射表
     * @return 版本列表
     */
    public List<ItineraryVersionSummaryResponse> toItineraryVersionSummaryResponse(IPage<ItineraryVersion> result, Long currentVersionId, Map<Long, Integer> dayCountMap){
        List<ItineraryVersionSummaryResponse> summaries = result.getRecords().stream()
                .map(version -> new ItineraryVersionSummaryResponse(
                        version.getId(),
                        version.getVersionNumber(),
                        version.getSourceSessionId(),
                        version.getChangeReason(),
                        Objects.equals(currentVersionId, version.getId()),
                        dayCountMap.getOrDefault(version.getId(), 0),
                        version.getCreatedAt()
                ))
                .toList();
        return summaries;
    }


    /**
     * 查询版本详情
     *
     * @param userId    当前用户 ID
     * @param planId    计划 ID
     * @param versionId 版本 ID
     * @return 版本详情
     */
    @Override
    public ItineraryVersionResponse getVersion(Long userId, Long planId, Long versionId) {
        // 1.校验计划归属
        TravelPlan travelPlan = travelPlanMapper.selectOne(
                new QueryWrapper<TravelPlan>()
                        .eq("id", planId)
                        .eq("user_id", userId)
        );
        if (travelPlan == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }

        // 2.校验版本属于这个计划
        ItineraryVersion version = itineraryVersionMapper.selectOne(
                new QueryWrapper<ItineraryVersion>()
                        .eq("travel_plan_id", planId)
                        .eq("id", versionId)
        );
        if (version == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }

        // 3.查这个版本的所有天
        List<ItineraryDay> days = itineraryDayMapper.selectList(
                new QueryWrapper<ItineraryDay>()
                        .eq("version_id", versionId)
                        .orderByAsc("day_number")
        );

        // 4.一次查出所有天的景点明细， 避免按天循环查询（N+1）
        // 若该版本下没有天是合法的（空行程），后续空集合短路即可，不抛异常
        List<Long> dayIds = days.stream().map(ItineraryDay::getId).toList();

        // SELECT * FROM itinerary_attraction WHERE day_id IN (...) ORDER BY sort_order
        List<ItineraryAttraction> attractionRows = dayIds.isEmpty()
                ? List.of()
                : itineraryAttractionMapper.selectList(
                        new QueryWrapper<ItineraryAttraction>()
                                .in("day_id", dayIds)
                                .orderByAsc("sort_order"));

        // 5.按天分组 + 查景点名字
        Map<Long, List<ItineraryAttraction>> attractionsByDayId = attractionRows.stream()
                .collect(Collectors.groupingBy(ItineraryAttraction::getDayId));

        // 收集去重后的景点ID：SELECT * FROM attraction WHERE id IN (...)
        List<Long> attractionIds = attractionRows.stream()
                .map(ItineraryAttraction::getAttractionId)
                .distinct()
                .toList();
        // 景点对象
        Map<Long, Attraction> attractionMap = attractionIds.isEmpty()
                ? Map.of()
                : attractionMapper.selectBatchIds(attractionIds).stream()
                        .collect(Collectors.toMap(Attraction::getId, a -> a));

        // 6.装配：版本 → 每天 → 每个景点（名称从 attractionMap 取）
        List<ItineraryDayResponse> dayResponses = days.stream()
                .map(day -> new ItineraryDayResponse(
                        day.getId(),
                        day.getDayNumber(),
                        day.getTravelDate(),
                        attractionsByDayId.getOrDefault(day.getId(), List.of()).stream()
                                .map(attr -> new ItineraryAttractionResponse(
                                        attr.getId(),
                                        attr.getAttractionId(),
                                        attractionMap.get(attr.getAttractionId()) == null
                                                ? null
                                                : attractionMap.get(attr.getAttractionId()).getName(),
                                        attr.getSortOrder(),
                                        attr.getArrivalTime(),
                                        attr.getVisitDuration(),
                                        attr.getNotes()))
                                .toList()))
                .toList();

        return new ItineraryVersionResponse(
                version.getId(),
                version.getTravelPlanId(),
                version.getVersionNumber(),
                version.getSourceSessionId(),
                version.getChangeReason(),
                // 是否当前版本：与 travel_plan.current_version_id 比较
                Objects.equals(travelPlan.getCurrentVersionId(), version.getId()),
                dayResponses,
                version.getCreatedAt());
    }

    /**
     * 恢复历史版本
     *
     * @param userId    当前用户 ID
     * @param planId    计划 ID
     * @param versionId 要恢复的历史版本 ID
     * @param request   恢复原因，可为空
     * @return
     */
    @Transactional
    @Override
    public ItineraryVersionResponse restore(Long userId, Long planId, Long versionId, RestoreVersionRequest request) {
        // 1. 校验计划归属与版本归属
        TravelPlan travelPlan = travelPlanMapper.selectOne(
                new QueryWrapper<TravelPlan>()
                        .eq("id", planId)
                        .eq("user_id", userId)
        );
        if (travelPlan == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }

        ItineraryVersion version = itineraryVersionMapper.selectOne(
                new QueryWrapper<ItineraryVersion>()
                        .eq("travel_plan_id", planId)
                        .eq("id", versionId)
        );
        if (version == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }

        // 2.创建新版本
        ItineraryVersion newVersion = new ItineraryVersion();
        newVersion.setTravelPlanId(travelPlan.getId());
        newVersion.setSourceSessionId(null);
        newVersion.setCreatedAt(LocalDateTime.now());
        ItineraryVersion lastVersion = itineraryVersionMapper.selectOne(
                new QueryWrapper<ItineraryVersion>()
                        .eq("travel_plan_id", planId)
                        .orderByDesc("version_number")
                        .last("limit 1")
        );
        if (lastVersion == null) {
            // 要恢复的目标版本已存在，说明计划下至少有一个版本；走到这里属于数据不一致
            throw new BusinessException(ErrorCode.INTERNAL_SERVER_ERROR, "版本数据异常：计划下没有任何版本");
        }
        newVersion.setVersionNumber(lastVersion.getVersionNumber() + 1);

        // 恢复原因必须落下痕迹：用户没填时由服务端生成默认说明
        String changeReason = request.getChangeReason();
        if (changeReason == null || changeReason.isBlank()) {
            changeReason = "恢复自 V" + version.getVersionNumber();
        }
        newVersion.setChangeReason(changeReason);
        // 更新数据库
        itineraryVersionMapper.insert(newVersion);

        // 3.拿到需要复制的原始数据_每日行程和景点
        List<ItineraryDay> days = itineraryDayMapper.selectList(
                new QueryWrapper<ItineraryDay>()
                        .eq("version_id", versionId)
                        .orderByAsc("day_number")
        );

        List<Long> dayIds = days.stream()
                .map(ItineraryDay::getId)
                .toList();
        List<ItineraryAttraction> attractions = dayIds.isEmpty()
                ? List.of()
                : itineraryAttractionMapper.selectList(
                new QueryWrapper<ItineraryAttraction>()
                        .in("day_id", dayIds)
        );

        // 4.复制真实数据_每日行程和景点
        Map<Long, Long> dayIdMap = new HashMap<>();
        days.forEach(day -> {
            ItineraryDay newDay = new ItineraryDay();
            newDay.setVersionId(newVersion.getId());
            newDay.setDayNumber(day.getDayNumber());
            newDay.setTravelDate(day.getTravelDate());

            itineraryDayMapper.insert(newDay);

            // 映射原始 ID 到新 ID
            dayIdMap.put(day.getId(), newDay.getId());
        });

        attractions.forEach(attr ->{
            ItineraryAttraction newAttraction = new ItineraryAttraction();
            newAttraction.setDayId(dayIdMap.get(attr.getDayId()));
            newAttraction.setAttractionId(attr.getAttractionId());
            newAttraction.setSortOrder(attr.getSortOrder());
            newAttraction.setArrivalTime(attr.getArrivalTime());
            newAttraction.setVisitDuration(attr.getVisitDuration());
            newAttraction.setNotes(attr.getNotes());
            itineraryAttractionMapper.insert(newAttraction);
        });

        // 5.更新旅行计划当前版本
        travelPlan.setCurrentVersionId(newVersion.getId());
        travelPlanMapper.updateById(travelPlan);

        // 6.返回新版本详情
        return getVersion(userId, planId, newVersion.getId());
    }
}
