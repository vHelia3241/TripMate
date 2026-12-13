package com.tripmate.planning.enums;

/**
 * 规划修订类型，对应 planning_revision.change_type
 */
public enum PlanningChangeType {

    /** 会话的首次需求提交 */
    INITIAL,

    /** 在已有需求基础上的调整 */
    ADJUSTMENT
}
