package com.tripmate.planning.enums;

/**
 * 规划会话状态
 *
 * <p>草稿不落库，因此没有"草稿已生成"这种服务端状态：
 * 草稿是否生成只有前端/Agent 知道，后端只在用户确认时写入正式版本。</p>
 */
public enum PlanningSessionStatus {

    /** 需求收集/调整中，尚未确认过任何版本 */
    COLLECTING_REQUIREMENT,

    /** 已至少确认生成过一个正式版本；后续调整仍复用该会话 */
    CONFIRMED
}
