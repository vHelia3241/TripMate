package com.tripmate.travelplan.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tripmate.common.exception.BusinessException;
import com.tripmate.common.exception.ErrorCode;
import com.tripmate.common.result.PageResult;
import com.tripmate.entity.TravelPlan;
import com.tripmate.mapper.TravelPlanMapper;
import com.tripmate.travelplan.dto.CreateTravelPlanRequest;
import com.tripmate.travelplan.dto.TravelPlanResponse;
import com.tripmate.travelplan.dto.UpdateTravelPlanRequest;
import com.tripmate.travelplan.service.TravelPlanService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/**
 * 旅行计划业务实现
 *
 * <p> 业务逻辑：</p>
 * <ul>
 *   <li><b>listByUserId</b>：用 {@code selectPage} 分页查询，必须按 user_id 过滤，
 *       按 created_at 倒序（同秒内用 id 倒序兜底），再组装成 {@code PageResult}。
 *       注意 {@code travelPlanMapper.selectList(null)} 会把全表查出来，
 *       等于把所有人的计划都返回给当前用户，是最典型的越权漏洞。</li>
 *   <li><b>create</b>：先校验日期区间（结束日期早于开始日期抛
 *       {@code BusinessException(ErrorCode.BAD_REQUEST)}），
 *       再把 userId 写进实体——这个值只能来自方法入参，绝不能从 request 里取；
 *       写入前把 created_at / updated_at 设为当前时间，保证响应里时间不为空。</li>
 *   <li><b>getOwned</b>：按 id 查；查不到、或查到了但 user_id 与入参不一致，
 *       都抛 {@code BusinessException(ErrorCode.NOT_FOUND)}。
 *       两种情况返回同一个结果，这样攻击者无法通过状态码差异判断某个 ID 是否存在。</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class TravelPlanServiceImpl implements TravelPlanService {

    private final TravelPlanMapper travelPlanMapper;

    /**
     * 分页查询用户的旅行计划
     *
     * @param userId 用户 ID
     * @param page   页码，从 1 开始
     * @param size   每页条数
     * @return 当前页数据及总条数
     */
    @Override
    public PageResult<TravelPlanResponse> listByUserId(Long userId, int page, int size) {
        QueryWrapper<TravelPlan> queryWrapper = new QueryWrapper<>();
        queryWrapper.eq("user_id", userId).orderByDesc("created_at").orderByDesc("id");
        Page<TravelPlan> p = new Page<>(page, size);
        Page<TravelPlan> travelPlans = travelPlanMapper.selectPage(p, queryWrapper);
        return new PageResult<>(travelPlans.getRecords().stream().map(this::toResponse).toList(),
                                travelPlans.getTotal(),
                                page,
                                size);
    }

    /**
     * 创建旅行计划
     *
     * @param userId 用户 ID
     * @param request 创建旅行计划请求
     * @return 旅行计划
     */
    @Override
    public TravelPlanResponse create(Long userId, CreateTravelPlanRequest request) {
        Integer numDays = resolveNumDays(request.getStartDate(), request.getEndDate(), request.getNumDays());
        LocalDateTime now = LocalDateTime.now();
        TravelPlan travelPlan = TravelPlan.builder()
                .userId(userId)
                .title(request.getTitle())
                .city(request.getCity())
                .startDate(request.getStartDate())
                .endDate(request.getEndDate())
                .numDays(numDays)
                .totalBudget(request.getTotalBudget())
                .createdAt(now)
                .updatedAt(now)
                .build();
        travelPlanMapper.insert(travelPlan);
        return toResponse(travelPlan);
    }
    /**
     * 获取用户拥有的旅行计划
     *
     * @param userId 用户 ID
     * @param planId 旅行计划 ID
     * @return 旅行计划
     */
    @Override
    public TravelPlanResponse getOwned(Long userId, Long planId) {
        QueryWrapper<TravelPlan> queryWrapper = new QueryWrapper<>();
        queryWrapper.eq("user_id", userId)
                    .eq("id", planId);
        TravelPlan travelPlan = travelPlanMapper.selectOne(queryWrapper);
        if (travelPlan == null){
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        return toResponse(travelPlan);
    }

    /**
     * 更新旅行计划
     *
     * <p>实现要点：把 user_id 和 id 一起放进更新条件，用受影响行数判断是否命中。
     * 行数为 0 说明计划不存在或不属于当前用户，统一抛 404。
     * 不要把"先查再改"拆成两步——两步之间数据可能被其他请求改动或删除（TOCTOU 竞态）。</p>
     *
     * @param userId  用户 ID
     * @param planId  旅行计划 ID
     * @param request 更新内容
     * @return 更新后的计划
     */
    @Override
    public TravelPlanResponse update(Long userId, Long planId, UpdateTravelPlanRequest request) {
        Integer numDays = resolveNumDays(request.getStartDate(), request.getEndDate(), request.getNumDays());

        TravelPlan update = TravelPlan.builder()
                .title(request.getTitle())
                .city(request.getCity())
                .startDate(request.getStartDate())
                .endDate(request.getEndDate())
                .numDays(numDays)
                .totalBudget(request.getTotalBudget())
                .updatedAt(LocalDateTime.now())
                .build();

        // 条件必须同时带 user_id：防止越权改他人计划；不要先查再改（TOCTOU 竞态）
        UpdateWrapper<TravelPlan> qw = new UpdateWrapper<>();
        qw.eq("user_id", userId).eq("id", planId);
        int rows = travelPlanMapper.update(update, qw);
        if (rows == 0) {
            // 计划不存在或不属于当前用户，统一 404，不泄露该 ID 是否存在
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        // rows > 0 说明 WHERE user_id + id 命中，取回的必属当前用户
        TravelPlan updated = travelPlanMapper.selectById(planId);
        return toResponse(updated);
    }

    /**
     * 删除旅行计划
     *
     * <p>与更新同理：删除条件必须同时包含 user_id 与 id，用受影响行数判断结果。
     * 删除成功返回 void，不返回被删数据，避免响应里带出多余信息。</p>
     *
     * @param userId 用户 ID
     * @param planId 旅行计划 ID
     */
    @Override
    public void delete(Long userId, Long planId) {
        QueryWrapper<TravelPlan> wrapper = new QueryWrapper<>();
        wrapper.eq("user_id", userId).eq("id", planId);
        int rows = travelPlanMapper.delete(wrapper);
        if (rows == 0) {
            // 不存在或不属于当前用户，统一 404
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
    }

    /**
     * 校验日期三态合法性，并返回应持久化的 numDays。create 与 update 共用。
     *
     * <p>规则：
     * <ul>
     *   <li>startDate 与 endDate 必须同时有值或同时为空，单边缺失 → 400；</li>
     *   <li>都有值时校验 end >= start（含相等，当天往返算 1 天），否则 400；
     *       numDays 由服务端按 end-start+1 回填，覆盖客户端传值；</li>
     *   <li>都为空时采纳 request 传入的 numDays（@Min 已保证 >=1，可为 null）。</li>
     * </ul>
     * 跨年安全：用 {@link ChronoUnit#DAYS} 计算，不要用 getDayOfYear()（跨年会算成负数）。
     */
    private Integer resolveNumDays(LocalDate startDate, LocalDate endDate, Integer requestedNumDays) {
        boolean hasStart = startDate != null;
        boolean hasEnd = endDate != null;
        if (hasStart != hasEnd) {
            throw new BusinessException(ErrorCode.BAD_REQUEST);
        }
        if (hasStart) {
            if (endDate.isBefore(startDate)) {
                throw new BusinessException(ErrorCode.BAD_REQUEST);
            }
            return (int) ChronoUnit.DAYS.between(startDate, endDate) + 1;
        }
        return requestedNumDays;
    }

    private TravelPlanResponse toResponse(TravelPlan entity) {
        return new TravelPlanResponse(
                entity.getId(),
                entity.getTitle(),
                entity.getCity(),
                entity.getStartDate(),
                entity.getEndDate(),
                entity.getNumDays(),
                entity.getTotalBudget(),
                entity.getCreatedAt()
        );
    }
}