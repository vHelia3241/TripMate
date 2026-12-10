package com.tripmate.travelplan.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 更新旅行计划请求参数
 *
 * <p>与创建请求字段一致，但刻意分成两个类型：后续更新可能允许部分字段（如只改标题），
 * 而创建必须是完整数据，两者的校验规则会分化。</p>
 *
 * <p>同样不包含 userId：计划归属不可变更，客户端无法通过更新请求把计划转给他人。</p>
 *
 * <p>日期与天数的三态语义同 {@link CreateTravelPlanRequest}：起止日期要么同时有值要么同时为空，
 * 单边缺失由 Service 判 400；日期已定时 numDays 由服务端回填。</p>
 */
@Data
public class UpdateTravelPlanRequest {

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
     * 计划游玩天数。起止日期已确定时被服务端覆盖为 end-start+1；日期未定时单独记录。
     */
    @Min(value = 1, message = "游玩天数至少为 1")
    private Integer numDays;

    /**
     * 总预算，允许为空，含义同创建：为空表示尚未确定。
     */
    @DecimalMin(value = "0.00", message = "总预算不能为负数")
    private BigDecimal totalBudget;
}
