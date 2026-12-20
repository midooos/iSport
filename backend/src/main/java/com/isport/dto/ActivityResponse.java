package com.isport.dto;

import java.util.Map;

public record ActivityResponse(long joined, long completed, long created,
                               Map<String, Long> bySport, Map<String, Long> byMonth) {
}
