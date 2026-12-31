/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.product;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.PrdProduct3dModelDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * 产品 3D 模型 Mapper
 *
 * <p>注意：这里刻意不用 {@code selectOne(wrapper)} —— 与 {@link ProductMapper#selectByBarcode}
 * 同一个坑（MyBatis-Plus 3.5.x 的 selectOne 在 PostgreSQL 上走游标，会拿到已关闭的 statement），
 * 统一用 selectList + LIMIT 1 规避。
 */
@Mapper
public interface PrdProduct3dModelMapper extends BaseMapperX<PrdProduct3dModelDO> {

    /** 启用 */
    int STATUS_ENABLED = 1;
    /** 停用（被同产品同 LOD 的新版本顶掉，保留以便回滚） */
    int STATUS_DISABLED = 0;

    /**
     * 幂等判定：同一产品 + 同一 LOD + 同一文件内容只存一份
     *
     * 唯一索引 uk_3dm_product_lod_hash 是最终兜底，这里先查一次是为了「重复上传直接返回旧行」，
     * 不去重写一遍文件、也不产生一条被立刻停用的新行。
     */
    default PrdProduct3dModelDO selectByProductLodHash(Long productId, Integer lod, String fileHash) {
        List<PrdProduct3dModelDO> list = selectList(new LambdaQueryWrapperX<PrdProduct3dModelDO>()
                .eq(PrdProduct3dModelDO::getProductId, productId)
                .eq(PrdProduct3dModelDO::getLod, lod)
                .eq(PrdProduct3dModelDO::getFileHash, fileHash)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    /** 某个产品的全部模型（含已停用的历史版本，按 LOD 升序、新版本在前） */
    default List<PrdProduct3dModelDO> selectListByProductId(Long productId) {
        return selectList(new LambdaQueryWrapperX<PrdProduct3dModelDO>()
                .eq(PrdProduct3dModelDO::getProductId, productId)
                .orderByAsc(PrdProduct3dModelDO::getLod)
                .orderByDesc(PrdProduct3dModelDO::getId));
    }

    /**
     * 停用同产品同 LOD 的其它版本（不删，保留可回滚）
     *
     * @return 被停用的行数
     */
    default int disableOtherVersions(Long productId, Integer lod, String keepFileHash) {
        return update(null, new LambdaUpdateWrapper<PrdProduct3dModelDO>()
                .eq(PrdProduct3dModelDO::getProductId, productId)
                .eq(PrdProduct3dModelDO::getLod, lod)
                .ne(PrdProduct3dModelDO::getFileHash, keepFileHash)
                .eq(PrdProduct3dModelDO::getStatus, STATUS_ENABLED)
                .set(PrdProduct3dModelDO::getStatus, STATUS_DISABLED));
    }

}
