package com.tripmate.planning.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;

/**
 * 正式版本中的单日行程
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ItineraryDayResponse {

    private Long id;

    private Integer dayNumber;

    private LocalDate travelDate;

    private List<ItineraryAttractionResponse> attractions;
}
