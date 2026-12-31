/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.system.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 部门详情 Response VO")
@Data
public class DeptDetailRespVO {

    @Schema(description = "部门编号", example = "100")
    private Long id;

    @Schema(description = "部门名称", example = "示例门店")
    private String name;

    @Schema(description = "父部门编号，0 表示顶层")
    private Long parentId;

    @Schema(description = "父部门名称，顶层为空")
    private String parentName;

    @Schema(description = "从根到本部门的名称路径，供面包屑", example = "[\"总部\",\"示例分公司\",\"示例门店\"]")
    private List<String> ancestorPath;

    @Schema(description = "显示顺序")
    private Integer sort;

    @Schema(description = "负责人编号")
    private Long leaderUserId;

    @Schema(description = "负责人姓名")
    private String leaderName;

    @Schema(description = "联系电话")
    private String phone;

    @Schema(description = "邮箱")
    private String email;

    @Schema(description = "状态：0 启用 1 停用")
    private Integer status;

    @Schema(description = "直属员工数")
    private Long userCount;

    @Schema(description = "直属下级部门数")
    private Long childCount;

    @Schema(description = "全部下级部门数（递归，不含自身）")
    private Integer descendantCount;

    /** 部门维护人看不到这个字段会以为数据丢了：删除前的引用数在这里先露一次 */
    @Schema(description = "关联业务数据条数（11 张业务表汇总），>0 时不允许删除")
    private Long businessRefCount;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;
}
