/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.space3d.SpacePackageRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.SpacePackageDO;
import org.springframework.web.multipart.MultipartFile;

/**
 * 3D 空间包服务：导入校验 / 存储 / 下载 / 导出 / CRUD
 *
 * 包二进制不入库、不入 git；落盘目录为 {storage-root}/{tenantId}/{packageDbId}/。
 */
public interface SpacePackageService {

    /**
     * 导入空间包：ZIP 安全校验 → manifest schema 校验 → 资产白名单 → 校验和对账 → 落盘入库
     *
     * @param instanceId HA 实例编号（可空，导入后仍可绑定实例）
     * @param projectId 关联项目编号（可空）
     * @param remark     备注（可空）
     * @param file       上传的 ZIP 包
     * @return 入库后的空间包记录（重复导入同版本且校验和一致时复用既有记录）
     */
    SpacePackageDO importPackage(Long instanceId, Long projectId, String remark, MultipartFile file);

    /** 详情，不存在抛 SPACE_PACKAGE_NOT_EXISTS */
    SpacePackageDO getPackage(Long id);

    /** 按包标识 + 版本查询（同租户），不存在抛 SPACE_PACKAGE_NOT_EXISTS */
    SpacePackageDO getPackage(String packageKey, String version);

    PageResult<SpacePackageDO> getPackagePage(PageParam pageParam, String keyword, Long projectId);

    /** 删除空间包：存在绑定 / 变换 / 场景记录时拒绝；删除落盘目录并清库 */
    void deletePackage(Long id);

    /** 读取包内资产文件字节；路径越界或文件不存在抛 SPACE_PACKAGE_ASSET_NOT_FOUND */
    byte[] readAsset(Long packageId, String relPath);

    /** 导出空间包：回写变换覆盖 → 重算校验和 → 重新打包 ZIP，返回文件名 / 校验和 / 字节 */
    ExportBundle exportPackage(Long packageId);

    /** 组装详情视图：manifest + 合并绑定 / 变换后的对象清单 + 场景清单 */
    SpacePackageRespVO buildDetail(SpacePackageDO pkg);

    /** 导出包内容载体 */
    record ExportBundle(String fileName, String sha256, byte[] bytes) {
    }
}
