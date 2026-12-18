package cn.iocoder.yudao.module.saas.controller.admin.project.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 项目 Response VO")
@Data
public class ProjectRespVO {

    @Schema(description = "编号")
    private Long id;

    @Schema(description = "部门编号")
    private Long deptId;

    @Schema(description = "项目编号")
    private String projectNo;

    @Schema(description = "项目名称")
    private String name;

    @Schema(description = "客户编号")
    private Long customerId;

    /** 客户姓名，列表页展示用；由 Controller 批量回填，避免前端再按 id 查一遍 */
    @Schema(description = "客户姓名")
    private String customerName;

    @Schema(description = "报价方案编号")
    private Long planId;

    @Schema(description = "合同编号")
    private Long contractId;

    /** 合同单号（HT2026...）；列表页展示，点进去按 contractId 打开合同详情 */
    @Schema(description = "合同单号")
    private String contractNo;

    /** 签约状态：1 未签约 2 签约中 3 已签约 */
    @Schema(description = "签约状态：1 未签约 2 签约中 3 已签约", example = "1")
    private Integer signStatus;

    @Schema(description = "签约完成时间")
    private LocalDateTime signTime;

    @Schema(description = "施工模板编号")
    private Long templateId;

    @Schema(description = "项目经理编号")
    private Long managerId;

    @Schema(description = "状态：1 待开工 2 施工中 3 已完成 4 已作废")
    private Integer status;

    @Schema(description = "计划开工日")
    private LocalDate startDate;

    @Schema(description = "计划完工日")
    private LocalDate planEndDate;

    @Schema(description = "施工地址")
    private String address;

    /**
     * 施工进度百分比（0-100）
     *
     * 由 Service 在分页结果上补算：已完工（status >= 2）的任务数 / 总任务数。
     * 不在 DO 上冗余存 —— 冗余列会在「任务状态改了但进度没同步」时变成脏数据。
     */
    @Schema(description = "施工进度（0-100）", example = "35")
    private Integer progress;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;
}
