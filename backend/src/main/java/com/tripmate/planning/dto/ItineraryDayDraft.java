package com.tripmate.planning.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;

/**
 * 草稿中的单日安排
 */
@Data
public class ItineraryDayDraft {

    @NotNull(message = "行程天数序号不能为空")
    @Min(value = 1, message = "行程天数序号从 1 开始")
    private Integer dayNumber;

    @NotNull(message = "行程日期不能为空")
    private LocalDate travelDate;

    @Valid
    @NotEmpty(message = "每天至少安排一个景点")
    private List<ItineraryAttractionDraft> attractions;
}
