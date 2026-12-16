package com.tripmate.planning.service.impl;

import com.tripmate.common.exception.BusinessException;
import com.tripmate.common.exception.ErrorCode;
import com.tripmate.planning.dto.*;
import com.tripmate.planning.service.PlanningService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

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

    /**
     * 开启规划会话
     * @param userId  当前用户 ID
     * @param request 计划 ID 与自然语言需求
     * @return 开启的规划会话信息
     */
    @Transactional
    @Override
    public PlanningSessionResponse startSession(Long userId, StartPlanningSessionRequest request) {
        // TODO 待实现
        return null;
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
        // TODO 待实现
        return null;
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
        // TODO 待实现
        return null;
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
        // TODO 待实现
        return null;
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
}
