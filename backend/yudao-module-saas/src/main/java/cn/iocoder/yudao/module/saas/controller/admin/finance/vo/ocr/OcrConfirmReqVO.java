package cn.iocoder.yudao.module.saas.controller.admin.finance.vo.ocr;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class OcrConfirmReqVO {
    private Long deptId;
    private Integer bizType;
    private LocalDateTime payTime;
    private String incomeType;
    private String expenseType;
    private Long projectId;
    private Long contractId;
    private Long customerId;
    private String remark;
}
