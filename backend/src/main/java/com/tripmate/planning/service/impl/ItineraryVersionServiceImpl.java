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
import com.tripmate.planning.dto.ItineraryVersionResponse;
import com.tripmate.planning.dto.ItineraryVersionSummaryResponse;
import com.tripmate.planning.dto.RestoreVersionRequest;
import com.tripmate.planning.service.ItineraryVersionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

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
        // TODO 待实现：校验计划归属 → 按 travel_plan_id + version_id 查版本 → 组装每日行程与景点名称
        return null;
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
    @Override
    public ItineraryVersionResponse restore(Long userId, Long planId, Long versionId, RestoreVersionRequest request) {
        // TODO 待实现：
        // 1. 校验计划归属与版本归属
        // 2. 事务内复制目标版本的每日行程与景点明细，生成新版本号
        // 3. source_session_id 置空，change_reason 记录恢复来源
        // 4. 更新 travel_plan.current_version_id
        throw new UnsupportedOperationException("待实现：恢复历史版本");
    }
}
