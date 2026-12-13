package com.tripmate.planning.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 提交 /调整旅行需求请求
 *
 * <p>每次提交都会生成一条 planning_revision 记录，并更新会话的当前需求快照。
 * 需求的结构化由 AI Skill 完成，本 DTO 只承载用户原话。</p>
 */
@Data
public class SubmitRequirementRequest {

    @NotBlank(message = "旅行需求不能为空")
    @Size(max = 2000, message = "旅行需求长度不能超过2000字")
    private String rawRequirement;
}
