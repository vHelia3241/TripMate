package com.tripmate.planning.controller;

import com.tripmate.common.result.Result;
import com.tripmate.common.security.CurrentUser;
import com.tripmate.planning.dto.ConfirmItineraryRequest;
import com.tripmate.planning.dto.ItineraryVersionResponse;
import com.tripmate.planning.dto.PlanningSessionResponse;
import com.tripmate.planning.dto.StartPlanningSessionRequest;
import com.tripmate.planning.dto.SubmitRequirementRequest;
import com.tripmate.planning.service.PlanningService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 规划接口：会话、需求修订、草稿确认
 *
 * <p>用户身份只从登录态获取；所有会话操作都按当前用户隔离。</p>
 */
@RestController
@RequestMapping("/api/planning/sessions")
@RequiredArgsConstructor
public class PlanningController {

    private final PlanningService planningService;
    private final CurrentUser currentUser;

    /**
     * 开启规划会话
     */
    @PostMapping
    public Result<PlanningSessionResponse> start(@Valid @RequestBody StartPlanningSessionRequest request) {
        return Result.success(planningService.startSession(currentUser.id(), request));
    }

    /**
     * 查询会话详情
     */
    @GetMapping("/{id}")
    public Result<PlanningSessionResponse> detail(@PathVariable Long id) {
        return Result.success(planningService.getSession(currentUser.id(), id));
    }

    /**
     * 提交或调整旅行需求
     */
    @PutMapping("/{id}/requirement")
    public Result<PlanningSessionResponse> submitRequirement(@PathVariable Long id,
                                                             @Valid @RequestBody SubmitRequirementRequest request) {
        return Result.success(planningService.submitRequirement(currentUser.id(), id, request));
    }

    /**
     * 确认草稿并生成正式版本
     */
    @PostMapping("/{id}/confirm")
    public Result<ItineraryVersionResponse> confirm(@PathVariable Long id,
                                                    @Valid @RequestBody ConfirmItineraryRequest request) {
        return Result.success(planningService.confirm(currentUser.id(), id, request));
    }
}
