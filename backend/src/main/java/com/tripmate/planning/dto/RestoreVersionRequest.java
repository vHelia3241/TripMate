package com.tripmate.planning.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 恢复历史版本请求
 *
 * <p>恢复不会覆盖或删除已有版本：服务端会以目标版本内容生成一个新的版本记录，
 * 版本号继续递增，历史保持完整。</p>
 */
@Data
public class RestoreVersionRequest {

    /** 恢复原因，如"恢复 V1 的景点安排"；为空时由服务端生成默认说明 */
    @Size(max = 255, message = "恢复原因长度不能超过255字")
    private String changeReason;
}
