/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.stock;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockInoutTypePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockInoutTypeSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockFlowDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockInoutTypeDO;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockFlowMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockInoutTypeMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.StockInoutTypeErrorCode.*;

/**
 * 出入库类型字典 Service 实现
 *
 * 这个字典的实际消费者是 stock_flow.biz_type：
 * 流水里只存 code（IN/OUT/...），列表页的中文名靠它翻译。
 * 所以「删除」和「改 code」都要从严 —— 它们是会让历史数据变成孤儿的高危动作。
 */
@Service
@Validated
@Slf4j
public class StockInoutTypeServiceImpl implements StockInoutTypeService {

    @Resource
    private StockInoutTypeMapper typeMapper;
    @Resource
    private StockFlowMapper stockFlowMapper;

    @Override
    public PageResult<StockInoutTypeDO> getTypePage(StockInoutTypePageReqVO reqVO) {
        return typeMapper.selectPage(reqVO);
    }

    @Override
    public List<StockInoutTypeDO> getSimpleList() {
        List<StockInoutTypeDO> list = typeMapper.selectListEnabled();
        return list.isEmpty() ? builtInFallback() : list;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createType(StockInoutTypeSaveReqVO reqVO) {
        String code = normalizeCode(reqVO.getCode());
        String name = reqVO.getName().trim();
        validateCodeUnique(code, null);
        validateNameUnique(name, null);

        StockInoutTypeDO type = BeanUtils.toBean(reqVO, StockInoutTypeDO.class);
        type.setId(null);
        type.setCode(code);
        type.setName(name);
        // 手工新增的一律不是内置项：内置只来自 SQL 预置，否则「内置不许删」这条规则会被绕过
        type.setBuiltIn(Boolean.FALSE);
        type.setSort(reqVO.getSort() == null ? 0 : reqVO.getSort());
        type.setStatus(reqVO.getStatus() == null ? 0 : reqVO.getStatus());
        typeMapper.insert(type);
        return type.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateType(StockInoutTypeSaveReqVO reqVO) {
        StockInoutTypeDO existing = validateTypeExists(reqVO.getId());
        String code = normalizeCode(reqVO.getCode());
        String name = reqVO.getName().trim();

        // 内置项的 code 写进过历史流水，改了流水就翻译不出名字了
        if (Boolean.TRUE.equals(existing.getBuiltIn()) && !Objects.equals(code, existing.getCode())) {
            throw exception(INOUT_TYPE_CODE_IMMUTABLE);
        }
        validateCodeUnique(code, existing.getId());
        validateNameUnique(name, existing.getId());

        StockInoutTypeDO updateObj = BeanUtils.toBean(reqVO, StockInoutTypeDO.class);
        updateObj.setCode(code);
        updateObj.setName(name);
        // built_in 不允许通过接口改：手工把普通项改成内置项，就等于给自己发了一张「永不可删」的免死牌
        updateObj.setBuiltIn(null);
        typeMapper.updateById(updateObj);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteType(Long id) {
        StockInoutTypeDO type = validateTypeExists(id);
        if (Boolean.TRUE.equals(type.getBuiltIn())) {
            throw exception(INOUT_TYPE_BUILT_IN_CANNOT_DELETE, type.getName());
        }
        Long used = stockFlowMapper.selectCount(new LambdaQueryWrapperX<StockFlowDO>()
                .eq(StockFlowDO::getBizType, type.getCode()));
        if (used != null && used > 0) {
            throw exception(INOUT_TYPE_IN_USE, used);
        }
        typeMapper.deleteById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateStatus(Long id, Integer status) {
        validateTypeExists(id);
        if (status == null || (status != 0 && status != 1)) {
            throw exception(INOUT_TYPE_STATUS_INVALID);
        }
        StockInoutTypeDO updateObj = new StockInoutTypeDO();
        updateObj.setId(id);
        updateObj.setStatus(status);
        typeMapper.updateById(updateObj);
    }

    // ==================== 私有方法 ====================

    private StockInoutTypeDO validateTypeExists(Long id) {
        StockInoutTypeDO type = id == null ? null : typeMapper.selectById(id);
        if (type == null) {
            throw exception(INOUT_TYPE_NOT_EXISTS);
        }
        return type;
    }

    private void validateCodeUnique(String code, Long excludeId) {
        StockInoutTypeDO exists = typeMapper.selectByCode(code);
        if (exists != null && !Objects.equals(exists.getId(), excludeId)) {
            throw exception(INOUT_TYPE_CODE_DUPLICATE, code);
        }
    }

    private void validateNameUnique(String name, Long excludeId) {
        StockInoutTypeDO exists = typeMapper.selectByName(name);
        if (exists != null && !Objects.equals(exists.getId(), excludeId)) {
            throw exception(INOUT_TYPE_NAME_DUPLICATE, name);
        }
    }

    /**
     * 编码统一大写去空格
     *
     * biz_type 在历史流水里全是 IN / OUT / TRANSFER / PICKOUT 这种大写，
     * 允许大小写混写的话，「in」和「IN」会变成两条不同类型，流水永远归不到一起。
     */
    private static String normalizeCode(String code) {
        return code == null ? null : code.trim().toUpperCase(Locale.ROOT);
    }

    /**
     * 字典为空时的内存兜底：内置 4 种
     *
     * 只用于下拉展示，不落库。id 故意留空 —— 前端不需要它（单据表单提交的是 code），
     * 给一个假 id 反而会让人以为可以拿它去调用修改接口。
     */
    private static List<StockInoutTypeDO> builtInFallback() {
        return List.of(
                fallback("IN", "入库", 1, 1),
                fallback("OUT", "出库", 2, 2),
                fallback("TRANSFER", "调拨", 1, 3),
                fallback("PICKOUT", "领料", 2, 4));
    }

    private static StockInoutTypeDO fallback(String code, String name, int direction, int sort) {
        StockInoutTypeDO type = new StockInoutTypeDO();
        type.setCode(code);
        type.setName(name);
        type.setDirection(direction);
        type.setBuiltIn(Boolean.TRUE);
        type.setSort(sort);
        type.setStatus(0);
        return type;
    }

}
