/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.product;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 产品图片 DO（一个产品多张）
 *
 * 与 prd_product.image_url 的关系：
 *   image_url 是「主图」的快捷字段（列表页、选品页直接读它，省一次关联查询），
 *   image_type = 1 的那条记录才是完整数据。两者必须一致，由 Service 在
 *   新增/设为主图/删除主图时同步 —— 这份冗余是刻意的，改的时候两边一起改。
 *
 * 只存 URL 不搬文件：12000 个产品 × 5 张图打包是 GB 级，客户私有化部署搬不动。
 */
@TableName("prd_product_image")
@Data
@EqualsAndHashCode(callSuper = true)
public class ProductImageDO extends TenantBaseDO {

    /** 主图：每个产品最多一张，且要与 prd_product.image_url 一致 */
    public static final int TYPE_MAIN = 1;
    /** 其他：导入时除第一张以外的图都落在这里 */
    public static final int TYPE_OTHER = 5;

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long productId;
    /** 图片地址，只存 URL */
    private String url;
    /** 1 主图 2 场景图 3 参数图 4 安装图 5 其他 */
    private Integer imageType;
    /** 冗余的图片分组 id，方便分组页按组出图 */
    private Long groupId;
    /** 排序，小的在前 */
    private Integer sort;
    /** 文件字节数，前端上传时带过来，可空 */
    private Integer fileSize;
    private Integer width;
    private Integer height;
}
