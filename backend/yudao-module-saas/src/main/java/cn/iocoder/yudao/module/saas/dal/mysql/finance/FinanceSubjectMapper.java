/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.finance;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.finance.FinanceSubjectDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

/**
 * 收支科目 Mapper
 *
 * 单条查询统一用 selectList + LIMIT 1，不用 selectOne(wrapper)：
 * 后者在 PG 上会走 DefaultSqlSession.selectCursor，偶发「statement 已经被关闭」。
 */
@Mapper
public interface FinanceSubjectMapper extends BaseMapperX<FinanceSubjectDO> {

    /**
     * 全量科目（含停用），一级在前、同级按 sort
     *
     * 科目表是「配置表」，量级永远是个位数到几十条，所以不分页：
     * 前端要用它拼两级树，分页反而会把父子拆到两页去。
     */
    default List<FinanceSubjectDO> selectListAll() {
        return selectList(new LambdaQueryWrapperX<FinanceSubjectDO>()
                .orderByAsc(FinanceSubjectDO::getDirection)
                .orderByAsc(FinanceSubjectDO::getSort)
                .orderByAsc(FinanceSubjectDO::getId));
    }

    /** 启用中的科目，供凭证表单下拉使用 */
    default List<FinanceSubjectDO> selectListEnabled(Integer direction) {
        return selectList(new LambdaQueryWrapperX<FinanceSubjectDO>()
                .eqIfPresent(FinanceSubjectDO::getDirection, direction)
                .eq(FinanceSubjectDO::getStatus, 0)
                .orderByAsc(FinanceSubjectDO::getSort)
                .orderByAsc(FinanceSubjectDO::getId));
    }

    /** 按方向 + 编码查一行（凭证的收支类别就是按这个口径反查中文名） */
    default FinanceSubjectDO selectByCode(Integer direction, String code) {
        List<FinanceSubjectDO> list = selectList(new LambdaQueryWrapperX<FinanceSubjectDO>()
                .eq(FinanceSubjectDO::getDirection, direction)
                .eq(FinanceSubjectDO::getCode, code)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    /** 按方向 + 名称查一行，用于重名校验 */
    default FinanceSubjectDO selectByName(Integer direction, String name) {
        List<FinanceSubjectDO> list = selectList(new LambdaQueryWrapperX<FinanceSubjectDO>()
                .eq(FinanceSubjectDO::getDirection, direction)
                .eq(FinanceSubjectDO::getName, name)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    /** 一次把多个编码翻译成中文名（凭证列表用，避免循环单查） */
    default List<FinanceSubjectDO> selectListByCodes(Integer direction, Collection<String> codes) {
        if (codes == null || codes.isEmpty()) {
            return List.of();
        }
        return selectList(new LambdaQueryWrapperX<FinanceSubjectDO>()
                .eq(FinanceSubjectDO::getDirection, direction)
                .in(FinanceSubjectDO::getCode, codes));
    }

    /** 子科目数量：删父级前必须为 0 */
    default Long selectCountByParentId(Long parentId) {
        return selectCount(new LambdaQueryWrapperX<FinanceSubjectDO>()
                .eq(FinanceSubjectDO::getParentId, parentId));
    }

    /**
     * 把 parent_id 显式写成 null（二级科目改成一级科目）
     *
     * updateById 会跳过实体里的 null 字段：用户把「上级科目」清空后，
     * 旧的 parent_id 会原样留在库里，页面上打开又是二级，改多少次都改不掉。
     */
    default void updateParentIdToNull(Long id) {
        update(null, new LambdaUpdateWrapper<FinanceSubjectDO>()
                .eq(FinanceSubjectDO::getId, id)
                .set(FinanceSubjectDO::getParentId, null));
    }

}
