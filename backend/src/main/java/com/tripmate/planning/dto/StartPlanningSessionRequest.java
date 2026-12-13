package com.tripmate.planning.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 开启规划会话请求
 *
 * <p>会话必须绑定一个属于当前用户的旅行计划：计划是版本归属的锚点，
 * 确认草稿时只在计划下新增版本，不再创建新的计划。</p>
 */
@Data
public class StartPlanningSessionRequest {

    /** 关联的旅行计划 ID，必须是当前用户自己的计划 */
    @NotNull(message = "旅行计划 ID 不能为空")
    private Long travelPlanId;

    /** 用户的自然语言需求原话 */
    @NotBlank(message = "旅行需求不能为空")
    @Size(max = 2000, message = "旅行需求长度不能超过2000字")
    private String rawRequirement;
}
