package com.hungthinh.hungthinh.models.entities.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum FeedbackCategory {
    MAINTENANCE("Bảo trì"),
    COMPLAINT("Khiếu nại"),
    SUGGESTION("Đề xuất"),
    EMERGENCY("Khẩn cấp"),
    OTHER("Khác");

    private final String displayName;
}
