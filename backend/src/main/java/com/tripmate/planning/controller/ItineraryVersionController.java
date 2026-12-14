package com.tripmate.planning.controller;

import com.tripmate.common.exception.BusinessException;
import com.tripmate.common.exception.ErrorCode;
import com.tripmate.common.result.PageResult;
import com.tripmate.common.result.Result;
import com.tripmate.common.security.CurrentUser;
import com.tripmate.planning.dto.ItineraryVersionResponse;
import com.tripmate.planning.dto.ItineraryVersionSummaryResponse;
import com.tripmate.planning.dto.RestoreVersionRequest;
import com.tripmate.planning.service.ItineraryVersionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 旅行计划版本接口：历史版本列表、详情与恢复
 *
 * <p>版本归属由旅行计划间接确定，路径中必须同时带上计划 ID，防止跨计划访问版本。</p>
 */
@RestController
@RequestMapping("/api/travel-plans/{planId}/versions")
@RequiredArgsConstructor
public class ItineraryVersionController {

    private static final int MAX_SIZE = 100;

    private final ItineraryVersionService itineraryVersionService;
    private final CurrentUser currentUser;

    /**
     * 分页查询历史版本，按版本号倒序
     */
    @GetMapping
    public Result<PageResult<ItineraryVersionSummaryResponse>> list(
            @PathVariable Long planId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        if (page < 1 || size < 1 || size > MAX_SIZE) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "分页参数不合法：page 从 1 开始，size 范围 1-" + MAX_SIZE);
        }
        return Result.success(itineraryVersionService.listByPlan(currentUser.id(), planId, page, size));
    }

    /**
     * 查询版本详情
     */
    @GetMapping("/{versionId}")
    public Result<ItineraryVersionResponse> detail(@PathVariable Long planId,
                                                   @PathVariable Long versionId) {
        return Result.success(itineraryVersionService.getVersion(currentUser.id(), planId, versionId));
    }

    /**
     * 恢复历史版本：生成一个新版本，不覆盖已有历史
     */
    @PostMapping("/{versionId}/restore")
    public Result<ItineraryVersionResponse> restore(@PathVariable Long planId,
                                                    @PathVariable Long versionId,
                                                    @Valid @RequestBody RestoreVersionRequest request) {
        return Result.success(itineraryVersionService.restore(currentUser.id(), planId, versionId, request));
    }
}
