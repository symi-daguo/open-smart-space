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
 * 产品 3D 模型资产 DO（表 prd_product_3d_model）
 *
 * <p>一个产品可以有多级细节（LOD），同一 LOD 换模型就新增一行（旧行停用不删），
 * 所以这张表是「追加式」的：file_hash 做去重与不可变长缓存，file_url 里带 hash 前 8 位，
 * 文件内容一变 URL 就变，浏览器/CDN 可以永久缓存旧 URL。
 *
 * <p>为什么 file_url 存相对路径（/models/...）：域名会变（本地、测试、生产三套），
 * 库里存绝对地址的话换域名就要全表刷一遍；交给 nginx 按 /models/ 映射静态目录即可。
 */
@TableName("prd_product_3d_model")
@Data
@EqualsAndHashCode(callSuper = true)
public class PrdProduct3dModelDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long productId;

    /** 冗余品类：切 3D 时按方案实际品类批量取 L1 低模，不用 join prd_product */
    private Long categoryId;

    /** 1 = 品类共享低模（≤100KB / ≤2000 面）  2 = 单品精模（≤500KB / ≤15000 面） */
    private Integer lod;

    /** 相对路径 /models/{productId}/{productId}-L{lod}-{hash8}.glb，由 nginx 静态服务 */
    private String fileUrl;

    /** sha256(文件内容)，64 位小写 hex */
    private String fileHash;

    /** 字节数 */
    private Integer fileSize;

    /** 三角面数（来自 GLB accessor.count，不解三角面） */
    private Integer triangles;

    /** JSON 字符串 {"w":0.086,"h":0.086,"d":0.0347}，单位米；w=x、h=y、d=z（glTF Y-up） */
    private String bbox;

    /** 材质风格：default / glass / white —— 同一几何可换材质重出 */
    private String materialStyle;

    /** 0 = 停用（被新版本顶掉）  1 = 启用 */
    private Integer status;

    private String remark;

}
