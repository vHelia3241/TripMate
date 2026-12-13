package com.tripmate.planning.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalTime;

/**
 * 正式版本中的单个景点安排
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ItineraryAttractionResponse {

    private Long id;

    private Long attractionId;

    /** 景点名称，由后端关联 attraction 表返回，便于前端直接展示 */
    private String attractionName;

    private Integer sortOrder;

    private LocalTime arrivalTime;

    private Integer visitDuration;

    private String notes;
}
