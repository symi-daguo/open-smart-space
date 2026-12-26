package cn.iocoder.yudao.module.saas.controller.admin.campaign.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class CampaignPageReqVO extends PageParam {
    private String name;
    private String channel;
    private Integer status;
    private Long deptId;
}
