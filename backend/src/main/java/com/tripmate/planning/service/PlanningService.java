package com.tripmate.planning.service;

import com.tripmate.planning.dto.ConfirmItineraryRequest;
import com.tripmate.planning.dto.ItineraryVersionResponse;
import com.tripmate.planning.dto.PlanningSessionResponse;
import com.tripmate.planning.dto.StartPlanningSessionRequest;
import com.tripmate.planning.dto.SubmitRequirementRequest;

/**
 * 规划会话与草稿确认业务接口
 *
 * <p>职责边界：本接口负责会话、需求修订、用户确认和正式保存；
 * 需求理解、景点推荐、行程生成由 AI 模块完成，AI 结果只能以草稿形式返回，
 * 必须经由 {@link #confirm(Long, Long, ConfirmItineraryRequest)} 校验后才会落库。</p>
 *
 * <p>所有方法显式接收 userId，Service 不感知 Web 安全上下文；
 * 会话或计划不属于该用户时，一律按"资源不存在"抛 404，不泄露 ID 是否存在。</p>
 */
public interface PlanningService {

    /**
     * 开启规划会话
     *
     * <p>规则：</p>
     * <ul>
     *   <li>travelPlanId 必须属于当前用户，否则 404；</li>
     *   <li>会话初始状态为 COLLECTING_REQUIREMENT；</li>
     *   <li>同时写入第 1 条修订记录（revisionNo=1，changeType=INITIAL），
     *       original/current 需求快照均取本次提交；</li>
     *   <li>需求结构化（提取城市、日期、预算等）由 AI 完成，
     *       AI 调用不得放在数据库事务内。</li>
     * </ul>
     *
     * @param userId  当前用户 ID
     * @param request 计划 ID 与自然语言需求
     * @return 新建的会话
     */
    PlanningSessionResponse startSession(Long userId, StartPlanningSessionRequest request);

    /**
     * 查询会话详情
     *
     * @param userId    当前用户 ID
     * @param sessionId 会话 ID
     * @return 会话详情，含解析后的需求快照
     */
    PlanningSessionResponse getSession(Long userId, Long sessionId);

    /**
     * 提交调整后的旅行需求
     *
     * <p>规则：</p>
     * <ul>
     *   <li>会话必须属于当前用户，否则 404；</li>
     *   <li>修订号在事务内按会话内最大值 +1，唯一索引 uk_session_revision 兜底防并发；</li>
     *   <li>changeType=ADJUSTMENT；current_requirement 更新为本次快照，original_requirement 不变；</li>
     *   <li>已确认过版本（CONFIRMED）的会话仍可继续提交，用于产生下一版。</li>
     * </ul>
     *
     * @param userId    当前用户 ID
     * @param sessionId 会话 ID
     * @param request   新的自然语言需求
     * @return 更新后的会话
     */
    PlanningSessionResponse submitRequirement(Long userId, Long sessionId, SubmitRequirementRequest request);

    /**
     * 确认草稿并生成正式版本
     *
     * <p>校验规则（确定性规则由 Java 完成，不交给模型判断）：</p>
     * <ul>
     *   <li>会话与关联计划都必须属于当前用户，否则 404；</li>
     *   <li>每日序号从 1 连续递增，travelDate 连续且与计划的起止日期一致；</li>
     *   <li>景点必须存在于 attraction 表，单日内 sortOrder 不重复；</li>
     *   <li>版本号在事务内按计划内最大值 +1，唯一索引 uk_plan_version 兜底。</li>
     * </ul>
     *
     * <p>事务边界：版本、每日行程、景点明细的写入与 travel_plan.current_version_id
     * 的更新必须在同一事务内；AI 调用不得出现在事务中。</p>
     *
     * @param userId    当前用户 ID
     * @param sessionId 会话 ID
     * @param request   完整草稿
     * @return 新建的正式版本详情
     */
    ItineraryVersionResponse confirm(Long userId, Long sessionId, ConfirmItineraryRequest request);
}
