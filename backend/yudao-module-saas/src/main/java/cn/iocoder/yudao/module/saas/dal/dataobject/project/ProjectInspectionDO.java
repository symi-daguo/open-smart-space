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

import java.time.LocalDateTime;

/**
 * 项目巡检单 DO
 *
 * 巡检项存 jsonb 而不是拆子表，理由与施工模板 stages 相同：
 *   巡检项是「一次巡检的现场记录」，永远整体读写（一次一张单），
 *   按项名统计没人会做。真正需要按状态捞出来跟进的只有「整改项」，
 *   那是另建的 biz_inspection_issue：整改项有生命周期和期限，必须能走索引。
 *
 * items 结构：[{"name":"线管固定","qualified":true,"remark":"","photos":["url"]}]
 *
 * 状态机（Service 里强校验）：
 *   1 待巡检 → 2 已巡检（全部合格）/ 3 有整改项（存在不合格项，自动生成整改项）
 *   3 有整改项 → 4 整改完成（该单下所有整改项都 >= 2 已整改）
 *   1/2/3 → 5 已作废
 */
@TableName(value = "biz_inspection", autoResultMap = true)
@Data
@EqualsAndHashCode(callSuper = true)
public class ProjectInspectionDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 巡检单号：XJ + yyyyMMdd + 4 位当日序号 */
    private String inspectionNo;

    private Long projectId;

    /** 1 定期巡检 2 专项巡检 3 整改复检 */
    private Integer type;

    /** 1 待巡检 2 已巡检 3 有整改项 4 整改完成 5 已作废 */
    private Integer status;

    /** 巡检项数组，JSON 字符串（字段名带 Json 后缀，避免 DO ↔ VO 同名拷贝把字符串当集合解析） */
    @TableField(value = "items", typeHandler = JsonbTypeHandler.class)
    private String itemsJson;

    /** 巡检人（可能是外部监理，所以同时存 id 与姓名快照） */
    private Long inspectorId;
    private String inspectorName;

    private LocalDateTime inspectTime;

    /** 结论自由文本：现场写「线管间距偏大，已口头交代整改」这种话，比一个枚举有用 */
    private String conclusion;

    /** 不合格项数量 = 本次生成的整改项条数 */
    private Integer issueCount;

    private String remark;

}
