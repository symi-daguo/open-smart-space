/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.plan;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 点位图图标 DO
 *
 * 一行是「一种点位长什么样」：中文名 + 英文标识 + 图（位图或 SVG）+ 属于哪一类。
 *
 * 放在 db/plan 包而不是 db/product：它的直接使用方是方案设计器
 * （plan_item.icon_key 取的就是这里的 icon_key），产品只是「引用一个图标」。
 * 表名前缀仍然是 prd_，因为图标是产品主数据的一部分，产品表单里要选它。
 *
 * 必须继承 TenantBaseDO：图标是租户自建的（每个集成商都有自己的图标习惯），
 * 拦截器靠基类判断「这张表要补 tenant_id」。
 */
@TableName("prd_point_icon")
@Data
@EqualsAndHashCode(callSuper = true)
public class PointIconDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 中文名，如「吸顶灯」 */
    private String name;

    /**
     * 英文标识，如 light-ceiling
     *
     * 这是 plan_item.icon_key 的取值来源。被方案引用后不建议再改：
     * 改了之后历史方案里的点位会全部回落成「按 point_type 兜底」的默认图标。
     */
    private String iconKey;

    /** 位图预览地址（走 /infra/file/upload 上传） */
    private String imageUrl;

    /** SVG 源码；imageUrl 为空时前端渲染它 */
    private String svgContent;

    /** 1 灯 / 2 开关 / 3 插座 / 4 传感器 / 5 窗帘 / 6 空调 / 7 面板 / 8 其他 */
    private Integer pointType;

    private Integer sort;

    /** 是否启用；停用后历史方案照旧显示，只是不再出现在新建选择里 */
    private Boolean enabled;

    /** 图标集：mdi / lucide / tabler（与 iconKey 前缀一致） */
    private String iconSet;

    /** 中文别名，逗号分隔；按产品名自动匹配图标时命中它 */
    private String keywords;

    /** 该点位类型的默认图标（每类一个） */
    private Boolean isDefault;
}
