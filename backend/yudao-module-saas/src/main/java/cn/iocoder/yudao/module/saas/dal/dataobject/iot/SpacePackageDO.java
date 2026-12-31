/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.iot;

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
 * 3D 空间包 DO
 *
 * 一条记录 = 一个导入的空间包（manifest + stats + 整包哈希 + 存储目录快照）。
 * 包二进制不入库、不入 git；落盘目录为 {storage-root}/{tenantId}/{packageDbId}/。
 *
 * stats_json / manifest_json 为 jsonb，必须 autoResultMap + JsonbTypeHandler，
 * 否则写入报 "column ... is of type jsonb but expression is of type character varying"。
 */
@TableName(value = "iot_space_package", autoResultMap = true)
@Data
@EqualsAndHashCode(callSuper = true)
public class SpacePackageDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 关联项目 prj_project.id */
    private Long projectId;

    /** 关联 HA 实例 iot_ha_instance.id */
    private Long instanceId;

    /** 包业务标识（manifest.package_id，对外字段名 packageKey） */
    private String packageId;

    /** 包版本（semver 风格） */
    private String version;

    /** manifest schema 版本 */
    private String schemaVersion;

    /** 包类型：reference / generated / custom */
    private String kind;

    /** 包标题 */
    private String title;

    /** 单位：meter */
    private String units;

    /** 坐标系：three.js-y-up */
    private String coordinateSystem;

    /** 缩放模式：display / real */
    private String scaleMode;

    /** 兼容的最低 HA 版本 */
    private String minHaVersion;

    /** 相对租户/包目录的存储根 */
    private String storageRoot;

    /** 上传 zip 字节的 SHA-256（64 位十六进制） */
    private String bundleSha256;

    /** 整包字节数 */
    private Long bundleBytes;

    /** 解压后文件条目数 */
    private Integer fileCount;

    /** 包统计 JSON（对象/房间/分区/场景/模型计数等） */
    @TableField(typeHandler = JsonbTypeHandler.class)
    private String statsJson;

    /** 包 manifest 原文 JSON */
    @TableField(typeHandler = JsonbTypeHandler.class)
    private String manifestJson;

    /** 1=正常 0=停用 */
    private Integer status;

    /** 乐观锁版本号，随更新递增 */
    private Integer revision;

    /** 导入时间 */
    private LocalDateTime importedAt;

    /** 备注 */
    private String remark;
}
