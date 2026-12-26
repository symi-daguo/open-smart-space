package cn.iocoder.yudao.module.saas.controller.admin.campaign.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class OperatingMapRespVO {
    private Long deptId;
    private String deptName;
    private Long customerCount;
    private Long projectCount;
    private Long campaignCount;
    private Long campaignLeadCount;
}
