package com.tripmate.travelplan.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 新建旅行计划请求参数
 *
 * <p>刻意不包含 userId：计划归属由服务端从登录态推导，客户端传入的 userId 一律忽略。
 * 这是防止横向越权（IDOR）的前提。</p>
 *
 * <p>日期与天数的三态语义（由 Service 层校验，本类只做字段级约束）：</p>
 * <ul>
 *   <li>起止日期<b>同时有值</b>：服务端按 end-start+1 回填 numDays，忽略客户端传入的 numDays；</li>
 *   <li>起止日期<b>同时为空</b>：只记录 numDays（如"去成都玩五天"）；</li>
 *   <li>日期与天数<b>都为空</b>：完全待定，也合法；</li>
 *   <li>只给 start 不给 end（或反过来）→ 非法，Service 抛 400。</li>
 * </ul>
 */
@Data
public class CreateTravelPlanRequest {

    @NotBlank(message = "计划标题不能为空")
    @Size(max = 50, message = "计划标题长度不能超过50位")
    private String title;

    @NotBlank(message = "旅行城市不能为空")
    @Size(max = 50, message = "旅行城市长度不能超过50位")
    private String city;

    /**
     * 开始日期，允许为空。与 endDate 必须同时有值或同时为空，单边缺失由 Service 判 400。
     */
    private LocalDate startDate;

    /**
     * 结束日期，允许为空。与 startDate 必须同时有值或同时为空。
     */
    private LocalDate endDate;

    /**
     * 计划游玩天数。起止日期已确定时，此值被服务端覆盖为 end-start+1；
     * 仅当日期未定时，单独记录用户期望的天数。
     */
    @Min(value = 1, message = "游玩天数至少为 1")
    private Integer numDays;

    /**
     * 总预算，允许为空。为空表示用户尚未确定预算，等待 AI 或后续补充，
     * 不要用 0 占位——0 会和"零预算"混淆。
     */
    @DecimalMin(value = "0.00", message = "总预算不能为负数")
    private BigDecimal totalBudget;
}
