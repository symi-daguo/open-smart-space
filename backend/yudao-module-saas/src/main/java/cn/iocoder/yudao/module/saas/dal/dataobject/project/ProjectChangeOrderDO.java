/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.project;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.saas.framework.mybatis.JsonbTypeHandler;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 项目变更单 DO
 *
 * 现场施工中发生的增项 / 减项 / 换品牌等变更，先开单留痕，客户确认后再落地。
 * 变更金额可能为正（增项）也可能为负（减项），换品牌单金额以差价为准。
 *
 * 状态机（Service 里强校验）：
 *   1 草稿 → 2 待客户确认 → 3 已确认 / 4 已拒绝
 *   1/2 → 5 已取消；3/4 是结论态，不可再改、不可作废
 *
 * itemsJson 字段故意叫 JSON 串而不是明细集合：VO 里 items 是 List，
 * 同名会让 BeanUtil 在 DO ↔ VO 拷贝时尝试「字符串转集合」，转换结果不可控；
 * 编解码统一走 Service 里的显式方法（与 ProjectAcceptanceDO.photosJson 同一套口径）。
 */
@TableName(value = "prj_change_order", autoResultMap = true)
@Data
@EqualsAndHashCode(callSuper = true)
public class ProjectChangeOrderDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 所属项目 */
    private Long projectId;

    /** 部门编号（数据权限锚点，创建时取项目所属部门） */
    private Long deptId;

    /** 变更单号：CO + yyyyMMdd + 4 位当日序号，系统生成，前端不可改 */
    private String changeNo;

    /** 变更标题，如「主卧增加智能窗帘」 */
    private String title;

    /** 变更类型：add 增项 / reduce 减项 / brand 换品牌 / other 其他 */
    private String changeType;

    /** 变更金额（增项为正，减项可为负） */
    private BigDecimal amount;

    /** 变更说明 */
    private String description;

    /**
     * 变更明细 JSON 数组：name / oldModel / newModel / qty / amount / remark
     *
     * 空数组也要落 "[]"，不能留 null：jsonb 列有默认值，前端拿 null 会渲染成「加载失败」。
     */
    @TableField(value = "items_json", typeHandler = JsonbTypeHandler.class)
    private String itemsJson;

    /** 状态：1 草稿 2 待客户确认 3 已确认 4 已拒绝 5 已取消 */
    private Integer status;

    /** 客户确认备注（确认 / 拒绝时填写） */
    private String confirmRemark;

    /** 客户确认时间（确认 / 拒绝结论落库的时间） */
    private LocalDateTime confirmTime;

}
