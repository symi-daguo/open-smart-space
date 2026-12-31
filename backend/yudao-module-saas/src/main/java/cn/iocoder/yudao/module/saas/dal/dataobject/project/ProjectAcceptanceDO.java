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
 * 项目验收单 DO
 *
 * 一行 = 一个项目 × 一个验收阶段的签字凭据。售后纠纷时客户说「当初是你们验收通过的」，
 * 这张单上的签字人、签字图片和现场照片就是唯一证据 —— 所以照片必须落库，
 * 不能只留一个「已通过」的状态。
 *
 * 必须先有 DO 才建表：租户拦截器靠实体类判断要不要拼 tenant_id 条件，
 * 用原生 SQL 查一张没有 DO 的新表，会安静地跨租户读到别家的验收单。
 *
 * 状态机（Service 里强校验）：
 *   1 草稿 → 2 待确认 → 3 已通过 / 4 需整改 / 5 不通过
 *   1/2 → 6 已作废（3/4/5 是结论态，不可作废）
 *
 * 验收阶段存 stage_name，取值口径与 prj_task.stage_name 完全一致：
 *   prj_project 没有 stage 列，阶段只存在于施工矩阵里，由施工模板的 stages 配置决定。
 *   这里不建外键（矩阵可能重生成），只保证同一项目同一阶段的有效单唯一（uk_biz_acceptance_stage）。
 */
@TableName(value = "biz_acceptance", autoResultMap = true)
@Data
@EqualsAndHashCode(callSuper = true)
public class ProjectAcceptanceDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 验收单号：YS + yyyyMMdd + 4 位当日序号，系统生成，前端不可改 */
    private String acceptanceNo;

    private Long projectId;

    /** 验收阶段名，如「管线敷设」「验收交付」 */
    private String stageName;
    /** 阶段顺序（冗余，列表页排序用；与 prj_task.stage_sort 同值） */
    private Integer stageSort;

    /** 1 草稿 2 待确认 3 已通过 4 需整改 5 不通过 6 已作废 */
    private Integer status;

    /** 客户签字人姓名 */
    private String signerName;
    private String signerPhone;

    /** 签字图片 URL（单张） */
    private String signImage;

    /**
     * 现场照片 URL 数组，JSON 字符串
     *
     * 字段名故意叫 photosJson 而不是 photos：VO 里 photos 是 List<String>，
     * 同名会让 BeanUtil 在 DO ↔ VO 拷贝时尝试「字符串转集合」，转换结果不可控。
     * 不同名之后，转换统一走 Service 里的显式编解码。
     */
    @TableField(value = "photos", typeHandler = JsonbTypeHandler.class)
    private String photosJson;

    /** 整改项备注：结论为需整改/不通过时必填 */
    private String reworkRemark;

    /** 验收时间（现场签字的时间，不一定等于创建时间） */
    private LocalDateTime acceptTime;

    /** 制单人（谁开的这张单） */
    private Long operatorId;
    /** 确认人（确认结论的人，通常是项目经理或监理） */
    private Long confirmUserId;
    private LocalDateTime confirmTime;
    private String confirmRemark;

    private String remark;

}
