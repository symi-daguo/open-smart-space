/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.finance;

import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.FinanceSubjectRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.FinanceSubjectSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.finance.FinanceSubjectDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.finance.VoucherDO;
import cn.iocoder.yudao.module.saas.dal.mysql.finance.FinanceSubjectMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.finance.VoucherMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.FinanceSettingErrorCode.*;

/**
 * 收支科目 Service 实现
 *
 * 这个字典的实际消费者是 fin_voucher.income_type / expense_type：
 * 凭证里只存 code 字符串，列表页的中文名靠它翻译。
 * 所以「删除」和「改 code」都要从严 —— 它们是会让历史数据变成孤儿的高危动作。
 */
@Service
@Validated
@Slf4j
public class FinanceSubjectServiceImpl implements FinanceSubjectService {

    private static final int DIRECTION_INCOME = 1;
    private static final int DIRECTION_EXPENSE = 2;
    private static final int STATUS_ENABLED = 0;
    private static final int STATUS_DISABLED = 1;

    /** 字段名带业务前缀：短名 subjectMapper 将来可能与别的板块的同名 bean 撞上，注入错对象 */
    @Resource
    private FinanceSubjectMapper financeSubjectMapper;
    @Resource
    private VoucherMapper financeVoucherMapper;

    @Override
    public List<FinanceSubjectRespVO> getSubjectTree() {
        List<FinanceSubjectDO> all = financeSubjectMapper.selectListAll();
        Map<Long, FinanceSubjectRespVO> nodes = new HashMap<>();
        List<FinanceSubjectRespVO> level1 = new ArrayList<>();
        for (FinanceSubjectDO subject : all) {
            FinanceSubjectRespVO node = BeanUtils.toBean(subject, FinanceSubjectRespVO.class);
            node.setChildren(new ArrayList<>());
            nodes.put(node.getId(), node);
            if (node.getParentId() == null) {
                level1.add(node);
            }
        }
        // 第二遍挂子级：父级可能排在子级后面，一遍循环会因为「父还没建好」丢子级
        for (FinanceSubjectDO subject : all) {
            if (subject.getParentId() == null) {
                continue;
            }
            FinanceSubjectRespVO parent = nodes.get(subject.getParentId());
            if (parent == null) {
                // 父级被删/被停用后残留的孤儿行：提升为一级显示，总比在页面上凭空消失好
                level1.add(nodes.get(subject.getId()));
                continue;
            }
            parent.getChildren().add(nodes.get(subject.getId()));
        }
        return level1;
    }

    @Override
    public List<FinanceSubjectDO> getSubjectOptions(Integer direction) {
        List<FinanceSubjectDO> list = financeSubjectMapper.selectListEnabled(direction);
        return list.isEmpty() ? builtInFallback(direction) : list;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createSubject(FinanceSubjectSaveReqVO reqVO) {
        Integer direction = validateDirection(reqVO.getDirection());
        String code = normalize(reqVO.getCode());
        String name = normalize(reqVO.getName());
        validateCodeUnique(direction, code, null);
        validateNameUnique(direction, name, null);
        Long parentId = validateParent(reqVO.getParentId(), direction, null);

        FinanceSubjectDO subject = BeanUtils.toBean(reqVO, FinanceSubjectDO.class);
        subject.setId(null);
        subject.setCode(code);
        subject.setName(name);
        subject.setDirection(direction);
        subject.setParentId(parentId);
        // 手工新增的一律不是内置项：内置只来自 SQL 预置，否则「内置不许删」这条规则能被绕过
        subject.setBuiltIn(Boolean.FALSE);
        subject.setSort(reqVO.getSort() == null ? 0 : reqVO.getSort());
        subject.setStatus(reqVO.getStatus() == null ? STATUS_ENABLED : reqVO.getStatus());
        financeSubjectMapper.insert(subject);
        return subject.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateSubject(FinanceSubjectSaveReqVO reqVO) {
        FinanceSubjectDO existing = validateSubjectExists(reqVO.getId());
        Integer direction = validateDirection(reqVO.getDirection());
        String code = normalize(reqVO.getCode());
        String name = normalize(reqVO.getName());

        // 内置项的 code 写进过历史凭证，改了凭证就翻译不出名字了
        if (Boolean.TRUE.equals(existing.getBuiltIn()) && !Objects.equals(code, existing.getCode())) {
            throw exception(FINANCE_SUBJECT_CODE_IMMUTABLE);
        }
        // 换方向等于让这个科目下的历史凭证全部归错列（income_type ↔ expense_type）
        if (!Objects.equals(direction, existing.getDirection())
                && hasChildren(existing.getId())) {
            throw exception(FINANCE_SUBJECT_HAS_CHILDREN, subjectChildCount(existing.getId()));
        }
        validateCodeUnique(direction, code, existing.getId());
        validateNameUnique(direction, name, existing.getId());
        Long parentId = validateParent(reqVO.getParentId(), direction, existing.getId());
        // 自己已经有子级却又要挂到别人下面 = 三级科目，直接拒
        if (parentId != null && hasChildren(existing.getId())) {
            throw exception(FINANCE_SUBJECT_MAX_LEVEL, existing.getName());
        }

        FinanceSubjectDO updateObj = BeanUtils.toBean(reqVO, FinanceSubjectDO.class);
        updateObj.setCode(code);
        updateObj.setName(name);
        updateObj.setDirection(direction);
        // built_in 不允许通过接口改：手工把普通项改成内置项，等于给自己发一张「永不可删」的免死牌
        updateObj.setBuiltIn(null);
        financeSubjectMapper.updateById(updateObj);
        // updateById 忽略 null：用户把「上级科目」清空（改成一级）时，旧 parent_id 会留在库里
        if (parentId == null) {
            financeSubjectMapper.updateParentIdToNull(existing.getId());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteSubject(Long id) {
        FinanceSubjectDO subject = validateSubjectExists(id);
        if (Boolean.TRUE.equals(subject.getBuiltIn())) {
            throw exception(FINANCE_SUBJECT_BUILT_IN_CANNOT_DELETE, subject.getName());
        }
        Long children = subjectChildCount(id);
        if (children != null && children > 0) {
            throw exception(FINANCE_SUBJECT_HAS_CHILDREN, children);
        }
        Long used = countVoucherUsage(subject);
        if (used != null && used > 0) {
            throw exception(FINANCE_SUBJECT_IN_USE, used);
        }
        financeSubjectMapper.deleteById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateStatus(Long id, Integer status) {
        validateSubjectExists(id);
        if (status == null || (status != STATUS_ENABLED && status != STATUS_DISABLED)) {
            throw exception(FINANCE_SUBJECT_STATUS_INVALID);
        }
        FinanceSubjectDO updateObj = new FinanceSubjectDO();
        updateObj.setId(id);
        updateObj.setStatus(status);
        financeSubjectMapper.updateById(updateObj);
    }

    // ==================== 私有方法 ====================

    private FinanceSubjectDO validateSubjectExists(Long id) {
        FinanceSubjectDO subject = id == null ? null : financeSubjectMapper.selectById(id);
        if (subject == null) {
            throw exception(FINANCE_SUBJECT_NOT_EXISTS);
        }
        return subject;
    }

    private Integer validateDirection(Integer direction) {
        if (direction == null || (direction != DIRECTION_INCOME && direction != DIRECTION_EXPENSE)) {
            throw exception(FINANCE_SUBJECT_DIRECTION_INVALID);
        }
        return direction;
    }

    /**
     * 校验上级科目：只能挂一级、方向必须一致、不能挂自己
     *
     * @return 归一后的 parentId；传 null 或 0 都当作「一级科目」
     */
    private Long validateParent(Long parentId, Integer direction, Long selfId) {
        if (parentId == null || parentId == 0L) {
            return null;
        }
        if (Objects.equals(parentId, selfId)) {
            throw exception(FINANCE_SUBJECT_PARENT_IS_SELF);
        }
        FinanceSubjectDO parent = financeSubjectMapper.selectById(parentId);
        if (parent == null) {
            throw exception(FINANCE_SUBJECT_NOT_EXISTS);
        }
        if (parent.getParentId() != null) {
            throw exception(FINANCE_SUBJECT_PARENT_NOT_LEVEL1);
        }
        if (!Objects.equals(parent.getDirection(), direction)) {
            throw exception(FINANCE_SUBJECT_PARENT_DIRECTION_MISMATCH);
        }
        return parent.getId();
    }

    private void validateCodeUnique(Integer direction, String code, Long excludeId) {
        FinanceSubjectDO exists = financeSubjectMapper.selectByCode(direction, code);
        if (exists != null && !Objects.equals(exists.getId(), excludeId)) {
            throw exception(FINANCE_SUBJECT_CODE_DUPLICATE, code);
        }
    }

    private void validateNameUnique(Integer direction, String name, Long excludeId) {
        FinanceSubjectDO exists = financeSubjectMapper.selectByName(direction, name);
        if (exists != null && !Objects.equals(exists.getId(), excludeId)) {
            throw exception(FINANCE_SUBJECT_NAME_DUPLICATE, name);
        }
    }

    private boolean hasChildren(Long id) {
        Long count = subjectChildCount(id);
        return count != null && count > 0;
    }

    private Long subjectChildCount(Long id) {
        return financeSubjectMapper.selectCountByParentId(id);
    }

    /**
     * 这个科目被多少张凭证用过
     *
     * 收入科目查 income_type，支出科目查 expense_type：两列是互斥的
     * （VoucherServiceImpl#normalizeTypes 会把另一边写成空串），所以不用 OR。
     */
    private Long countVoucherUsage(FinanceSubjectDO subject) {
        LambdaQueryWrapperX<VoucherDO> wrapper = new LambdaQueryWrapperX<>();
        if (Objects.equals(subject.getDirection(), DIRECTION_EXPENSE)) {
            wrapper.eq(VoucherDO::getExpenseType, subject.getCode());
        } else {
            wrapper.eq(VoucherDO::getIncomeType, subject.getCode());
        }
        return financeVoucherMapper.selectCount(wrapper);
    }

    /** 编码/名称统一去首尾空格；不做大小写归一 —— 科目编码里中文是常态，「回款」没有大小写 */
    private static String normalize(String value) {
        return value == null ? null : value.trim();
    }

    /**
     * 字典为空时的内存兜底：与 SQL 预置的内置项完全一致
     *
     * 只用于下拉展示，不落库。id 故意留空 —— 前端下拉提交的是 code，给假 id
     * 反而会让人以为可以拿它去调用修改接口。
     */
    private static List<FinanceSubjectDO> builtInFallback(Integer direction) {
        List<FinanceSubjectDO> all = List.of(
                fallback("收入", "收入", DIRECTION_INCOME),
                fallback("回款", "回款", DIRECTION_INCOME),
                fallback("预收", "预收", DIRECTION_INCOME),
                fallback("其他", "其他", DIRECTION_INCOME),
                fallback("支出", "支出", DIRECTION_EXPENSE),
                fallback("采购", "采购", DIRECTION_EXPENSE),
                fallback("人工", "人工", DIRECTION_EXPENSE),
                fallback("材料", "材料", DIRECTION_EXPENSE),
                fallback("差旅", "差旅", DIRECTION_EXPENSE),
                fallback("其他", "其他", DIRECTION_EXPENSE));
        if (direction == null) {
            return all;
        }
        List<FinanceSubjectDO> filtered = new ArrayList<>();
        for (FinanceSubjectDO subject : all) {
            if (Objects.equals(subject.getDirection(), direction)) {
                filtered.add(subject);
            }
        }
        return filtered;
    }

    private static FinanceSubjectDO fallback(String code, String name, int direction) {
        FinanceSubjectDO subject = new FinanceSubjectDO();
        subject.setCode(code);
        subject.setName(name);
        subject.setDirection(direction);
        subject.setBuiltIn(Boolean.TRUE);
        subject.setSort(0);
        subject.setStatus(STATUS_ENABLED);
        return subject;
    }

}
