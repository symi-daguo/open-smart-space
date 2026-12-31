/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.framework.wanshifu.core.bo;

import lombok.Data;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 万师傅下单请求业务对象。
 *
 * <p>文档：<a href="https://apifox.com/apidoc/docs-site/949528/doc-716798">下单接口文档</a>
 *
 * <p>只保留<b>必传字段 + 常用可选字段</b>。文档里那几十个字段（物流/返货/打木架/门洞…）
 * 属于特定服务类型才需要的，本系统派工场景用不到，不预先塞一堆 null 进请求体——
 * 多余字段在对方接口变更时反而会变成兼容负担。
 *
 * <p><b>{@code version} 必须是固定值 {@code "v3"}</b>，这是文档里最容易被漏掉的必传项。
 */
@Data
public class WanshifuOrderCreateBO {

    /** 版本号，固定 v3（文档要求，必传） */
    private String version = "v3";

    /** 第三方订单号（我方派工单号），保证唯一 */
    private String orderId;

    /** 服务类目，见文档「目前支持的服务类目和类型」 */
    private Integer serveCategory;

    /** 服务类型，见文档「目前支持的服务类目和类型」 */
    private Integer serveType;

    /**
     * 下单模式：0=报价招标 1=一口价_下单即付 2=一口价_抢单后付。
     *
     * <p>本系统默认 0（报价招标）——派工场景要先看报价再定，一口价容易报高。
     */
    private Integer orderModel = 0;

    /** 指派类型：master=师傅（默认） enterprise=总包 */
    private String spType = "master";

    /** 客户姓名 */
    private String buyerName;

    /** 客户手机号（正则 ^1[3456789][0-9]{9}$） */
    private String buyerPhone;

    /** 客户地址-省 */
    private String province;

    /** 客户地址-市 */
    private String city;

    /** 客户地址-区/县 */
    private String county;

    /** 客户详细地址（除省市区外） */
    private String address;

    /** 商家联系人姓名 */
    private String contactName;

    /** 商家联系人手机号（支持 400 电话） */
    private String contactPhone;

    /** 客户备注（可写 SN 码、门禁密码、宠物提醒等） */
    private String buyerNote;

    /** 期望服务日期 yyyy-MM-dd */
    private String expectCompleteTime;

    /** 订单销售金额（可选，便于对方展示） */
    private BigDecimal salesAmount;

    /** 商品列表（至少一条） */
    private List<Goods> goodsList = new ArrayList<>();

    /** 商品明细 */
    @Data
    public static class Goods {

        /** 商品数量 */
        private Integer goodsNumber;

        /** 商品型号（一口价下单必传；报价单可不传） */
        private String goodsName;

        /** 第三方商品 id（不采用图库映射时必传） */
        private String goodsId;

        /** 商品图片地址，多张用英文逗号隔开 */
        private String goodsImgUrl;

        /** 特殊要求 / 故障描述 */
        private String goodsNote;

        /** 是否套装：0 否 1 是 */
        private Integer isSuit = 0;
    }
}
