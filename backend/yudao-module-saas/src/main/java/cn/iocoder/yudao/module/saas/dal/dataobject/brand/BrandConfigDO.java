/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.brand;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.saas.framework.mybatis.JsonbTypeHandler;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 品牌配置 DO
 *
 * 一个租户一行（uk_brand_config_tenant 唯一索引保证）。
 * 这套配置是「白标」的全部来源：换一个公司用，只改这里，代码一行不用动。
 *
 * 覆盖范围：
 *  - 名称类：brand_name / brand_short / slogan / company_name
 *  - 图形类：logo_light / logo_dark / logo_mark / favicon / login_bg
 *  - 色彩类：color_config（jsonb，存 CSS 变量覆盖值）/ theme_code（预设主题）
 *  - 文案类：copyright / icp_no / contact_phone
 *
 * 前端拿到后在启动时注入：document.title、Logo 文字、favicon、CSS 变量。
 * 代码里不出现任何品牌字面量 —— 由 scripts/check-brand.mjs 机器校验。
 */
@TableName(value = "brand_config", autoResultMap = true)
@Data
@EqualsAndHashCode(callSuper = true)
public class BrandConfigDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 平台全称，用于浏览器标题与侧栏全称，如「智能空间平台」 */
    private String brandName;

    /** 品牌 logo 文字，空间不足时用（折叠态、移动端），如「智能空间平台」 */
    private String brandShort;

    /** 一句话标语，登录页与关于页展示 */
    private String slogan;

    /** 公司主体全称，版权行用 */
    private String companyName;

    /** 浅色底用的 Logo（深色图形） */
    private String logoLight;

    /** 深色底用的 Logo（浅色图形） */
    private String logoDark;

    /** 方形标记，favicon 与折叠态用 */
    private String logoMark;

    /** 浏览器标签图标 */
    private String favicon;

    /** 登录页背景图 */
    private String loginBg;

    /**
     * 色彩配置，JSON 字符串
     *
     * 形如 {"primary":"#4F46E5","primaryEnd":"#6D3BEF","accent":"#0FB5A5"}
     * 前端逐项覆盖 CSS 变量，未提供的项用主题默认值。
     */
    @TableField(typeHandler = JsonbTypeHandler.class)
    private String colorConfig;

    /** 预设主题编码：default / catering / wellness / hotel */
    private String themeCode;

    /** 版权文案 */
    private String copyright;

    /** 备案号 */
    private String icpNo;

    /** 客服电话 */
    private String contactPhone;

    /** 状态：0 启用 1 停用 */
    private Integer status;
}
