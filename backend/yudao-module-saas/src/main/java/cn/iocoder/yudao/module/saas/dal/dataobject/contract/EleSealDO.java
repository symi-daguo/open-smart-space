/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.contract;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 电子印章 DO
 *
 * 必须先有 DO 才建表：租户拦截器靠实体类判断要不要拼 tenant_id 条件，
 * 用原生 SQL 查一张没有 DO 的新表，会安静地跨租户读到别家的公章。
 *
 * 图片不存字节：印章图走 infra 文件存储（/infra/file/upload），这里只留 URL。
 * 存 bytea 会让每次列表查询都把几十 KB 的 PNG 一起拉出来，列表页必然变慢。
 */
@TableName("ele_seal")
@Data
@EqualsAndHashCode(callSuper = true)
public class EleSealDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private String name;

    /** 1 企业公章 2 合同章 3 个人签名章 */
    private Integer sealType;

    private String imageUrl;

    /**
     * 图片原始像素宽高
     *
     * 盖章时按「页面预留框」等比缩放，缺了这两列就只能把图片硬拉成正方形，
     * 圆章会变椭圆。前端上传后由 canvas 读出自然尺寸一并提交。
     */
    private Integer imageWidth;
    private Integer imageHeight;

    /** 不透明度，0~100 百分比（前端滑块口径；转 0~1 的 alpha 在 PdfContractEngine 里做） */
    private Integer opacity;

    /** 是否默认章：1 是。同租户同时只有一枚，由唯一索引 uk_ele_seal_default 兜底 */
    private Integer defaultFlag;

    /** 1 启用 0 停用 */
    private Integer enabled;

}
