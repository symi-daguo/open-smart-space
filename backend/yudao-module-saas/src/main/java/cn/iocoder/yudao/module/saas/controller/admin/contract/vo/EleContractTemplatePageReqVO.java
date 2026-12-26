package cn.iocoder.yudao.module.saas.controller.admin.contract.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "管理后台 - 合同模板分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class EleContractTemplatePageReqVO extends PageParam {

    @Schema(description = "模板名称（模糊）")
    private String name;

    @Schema(description = "模板编号（模糊）")
    private String templateNo;

    @Schema(description = "1 启用 0 停用")
    private Integer enabled;

}
