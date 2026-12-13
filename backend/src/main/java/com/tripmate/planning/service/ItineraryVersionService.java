package com.tripmate.planning.service;

import com.tripmate.common.result.PageResult;
import com.tripmate.planning.dto.ItineraryVersionResponse;
import com.tripmate.planning.dto.ItineraryVersionSummaryResponse;
import com.tripmate.planning.dto.RestoreVersionRequest;

/**
 * 旅行计划版本查询与恢复业务接口
 *
 * <p>版本归属通过旅行计划间接确定：任何操作都必须先校验计划属于当前用户，
 * 再校验版本属于该计划，任一不满足都按 404 处理，避免通过版本 ID 遍历他人行程。</p>
 */
public interface ItineraryVersionService {

    /**
     * 分页查询计划的历史版本，按版本号倒序
     *
     * @param userId 当前用户 ID
     * @param planId 计划 ID
     * @param page   页码，从 1 开始
     * @param size   每页条数
     * @return 版本列表，含是否为当前版本
     */
    PageResult<ItineraryVersionSummaryResponse> listByPlan(Long userId, Long planId, int page, int size);

    /**
     * 查询版本详情（含每日行程与景点明细）
     *
     * @param userId    当前用户 ID
     * @param planId    计划 ID
     * @param versionId 版本 ID
     * @return 版本详情
     */
    ItineraryVersionResponse getVersion(Long userId, Long planId, Long versionId);

    /**
     * 恢复历史版本
     *
     * <p>不删除、不覆盖任何已有版本：以目标版本内容复制生成新的版本记录，
     * 版本号继续递增，source_session_id 为空，并在 change_reason 记录恢复来源；
     * 同时把旅行计划的 current_version_id 指向新版本。整个复制过程在一个事务内完成。</p>
     *
     * @param userId    当前用户 ID
     * @param planId    计划 ID
     * @param versionId 要恢复的历史版本 ID
     * @param request   恢复原因，可为空
     * @return 新生成的版本详情
     */
    ItineraryVersionResponse restore(Long userId, Long planId, Long versionId, RestoreVersionRequest request);
}
