package cn.iocoder.yudao.module.saas.controller.admin.iot.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "管理后台 - HA 实例分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class HaInstancePageReqVO extends PageParam {

    @Schema(description = "实例名称（模糊）", example = "南京")
    private String name;

    @Schema(description = "状态：0 未连接 1 在线 2 离线 3 异常", example = "1")
    private Integer status;


    /** 当前账号可见的实例集合（内部字段，不接受前端传值） */
    @Schema(hidden = true)
    private java.util.Set<Long> visibleIds;
}
