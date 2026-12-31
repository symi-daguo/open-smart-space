/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.purchase;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseRequisitionPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseRequisitionRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseRequisitionSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.purchase.PurchaseRequisitionDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.purchase.PurchaseRequisitionItemDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.purchase.SupplierDO;
import cn.iocoder.yudao.module.saas.dal.mysql.product.ProductMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.project.ProjectMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.purchase.PurchaseRequisitionItemMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.purchase.PurchaseRequisitionMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.purchase.SupplierMapper;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import cn.iocoder.yudao.module.saas.enums.PurchaseApprovalActionEnum;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.PurchaseExtraErrorCode.*;

/**
 * 要货单 Service 实现
 *
 * 状态机：1 草稿 → 2 待审批 → 3 已通过 / 4 已驳回；3 已通过 → 5 已转采购（终态）。
 * 转采购只允许一次：转两次会生成两张内容相同的采购单，同一批需求被采购两遍。
 * 转单细节（建采购单、回写来源单号、留痕）在 PurchaseRequisitionConvertHelper；
 * 读侧组装在 PurchaseRequisitionQueryHelper —— 本类只管写与状态机。
 */
@Service
@Validated
@Slf4j
public class PurchaseRequisitionServiceImpl implements PurchaseRequisitionService {

    public static final int STATUS_DRAFT = 1;
    public static final int STATUS_PENDING = 2;
    public static final int STATUS_APPROVED = 3;
    public static final int STATUS_REJECTED = 4;
    public static final int STATUS_CONVERTED = 5;

    private static final String REQ_NO_PREFIX = "YL";
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final int REQ_NO_MAX_ATTEMPTS = 3;
    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final int REMARK_MAX_LENGTH = 255;

    private static final Map<Integer, String> STATUS_LABELS = Map.of(
            STATUS_DRAFT, "草稿", STATUS_PENDING, "待审批", STATUS_APPROVED, "已通过",
            STATUS_REJECTED, "已驳回", STATUS_CONVERTED, "已转采购");

    /** 可改可删可提交：草稿与已驳回（驳回后改完再提交是常态） */
    private static final Set<Integer> EDITABLE_STATUS = Set.of(STATUS_DRAFT, STATUS_REJECTED);

    @Resource
    private PurchaseRequisitionMapper reqMapper;
    @Resource
    private PurchaseRequisitionItemMapper itemMapper;
    @Resource
    private SupplierMapper supplierMapper;
    @Resource
    private ProductMapper productMapper;
    @Resource
    private ProjectMapper projectMapper;
    @Resource
    private PurchaseApprovalLogHelper approvalLogHelper;
    @Resource
    private PurchaseRequisitionQueryHelper queryHelper;
    @Resource
    private PurchaseRequisitionConvertHelper convertHelper;
    @Resource
    private PlatformTransactionManager transactionManager;

    // ==================== 创建 / 修改 ====================

    /**
     * 创建要货单（单号 YL + yyyyMMdd + 4 位当日序号）
     *
     * 并发靠 uk_pur_requisition_no(tenant_id, req_no) 兜底，撞号时用 TransactionTemplate
     * 把「取号 + 插单 + 插明细」整个短事务回滚再重试。刻意不加 @Transactional：
     * 重试必须在事务外，否则第一次失败会把外层事务标成 rollback-only，后面几次也一定回滚。
     */
    @Override
    public Long createRequisition(PurchaseRequisitionSaveReqVO reqVO) {
        ProjectDO project = validateProject(reqVO.getProjectId());
        if (reqVO.getSupplierId() != null) {
            validateSupplier(reqVO.getSupplierId());
        }
        List<PurchaseRequisitionItemDO> items = buildItems(reqVO.getItems());

        PurchaseRequisitionDO req = new PurchaseRequisitionDO();
        req.setDeptId(resolveDeptId(reqVO.getDeptId()));
        req.setProjectId(project.getId());
        req.setProjectName(project.getName());
        req.setSupplierId(reqVO.getSupplierId());
        req.setRequireDate(reqVO.getRequireDate());
        req.setApplicantId(SecurityFrameworkUtils.getLoginUserId());
        req.setStatus(STATUS_DRAFT);
        req.setRemark(clip(reqVO.getRemark(), 512));

        TransactionTemplate template = new TransactionTemplate(transactionManager);
        for (int attempt = 1; ; attempt++) {
            try {
                Long id = template.execute(status -> {
                    req.setReqNo(nextReqNo());
                    reqMapper.insert(req);
                    for (PurchaseRequisitionItemDO item : items) {
                        item.setReqId(req.getId());
                        itemMapper.insert(item);
                    }
                    return req.getId();
                });
                log.info("[createRequisition][要货单 {} 创建成功，项目={}，明细 {} 行]",
                        req.getReqNo(), req.getProjectId(), items.size());
                return id;
            } catch (DuplicateKeyException e) {
                if (attempt >= REQ_NO_MAX_ATTEMPTS) {
                    log.error("[createRequisition][要货单号连续 {} 次冲突] reqNo={}", attempt, req.getReqNo());
                    throw exception(REQUISITION_NO_CONFLICT);
                }
                log.warn("[createRequisition][要货单号冲突，重试第 {} 次] reqNo={}", attempt, req.getReqNo());
                req.setId(null);
                req.setReqNo(null);
                items.forEach(item -> item.setReqId(null));
            }
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateRequisition(PurchaseRequisitionSaveReqVO reqVO) {
        PurchaseRequisitionDO exists = validateRequisition(reqVO.getId());
        if (!EDITABLE_STATUS.contains(exists.getStatus())) {
            throw exception(REQUISITION_UPDATE_FORBIDDEN, statusLabel(exists.getStatus()));
        }
        ProjectDO project = validateProject(reqVO.getProjectId());
        if (reqVO.getSupplierId() != null) {
            validateSupplier(reqVO.getSupplierId());
        }
        List<PurchaseRequisitionItemDO> items = buildItems(reqVO.getItems());

        PurchaseRequisitionDO updateObj = new PurchaseRequisitionDO();
        updateObj.setId(reqVO.getId());
        updateObj.setDeptId(resolveDeptId(reqVO.getDeptId()));
        updateObj.setProjectId(project.getId());
        updateObj.setProjectName(project.getName());
        updateObj.setSupplierId(reqVO.getSupplierId());
        updateObj.setRequireDate(reqVO.getRequireDate());
        updateObj.setRemark(clip(reqVO.getRemark(), 512));
        // 单号与状态不允许通过编辑接口改；驳回意见保留 —— 那是留痕，不能因为改单而消失
        reqMapper.updateById(updateObj);

        itemMapper.deleteByReqId(reqVO.getId());
        for (PurchaseRequisitionItemDO item : items) {
            item.setReqId(reqVO.getId());
            itemMapper.insert(item);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteRequisition(Long id) {
        PurchaseRequisitionDO exists = validateRequisition(id);
        if (!EDITABLE_STATUS.contains(exists.getStatus())) {
            throw exception(REQUISITION_DELETE_FORBIDDEN, statusLabel(exists.getStatus()));
        }
        itemMapper.deleteByReqId(id);
        reqMapper.deleteById(id);
    }

    // ==================== 状态流转 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void submitRequisition(Long id) {
        PurchaseRequisitionDO req = validateRequisition(id);
        ensureStatus(req, EDITABLE_STATUS, "提交审批");
        if (reqMapper.updateStatusIfMatch(id, req.getStatus(), STATUS_PENDING) == 0) {
            throw exception(REQUISITION_STATUS_CHANGED, statusLabel(latestStatus(id)));
        }
        approvalLogHelper.write(PurchaseApprovalActionEnum.DOC_REQUISITION, id, req.getReqNo(),
                PurchaseApprovalActionEnum.SUBMIT, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void approveRequisition(Long id, String opinion) {
        PurchaseRequisitionDO req = validateRequisition(id);
        ensureStatus(req, Set.of(STATUS_PENDING), "审批通过");
        if (reqMapper.updateStatusIfMatch(id, STATUS_PENDING, STATUS_APPROVED) == 0) {
            throw exception(REQUISITION_STATUS_CHANGED, statusLabel(latestStatus(id)));
        }
        markAudit(id, opinion);
        approvalLogHelper.write(PurchaseApprovalActionEnum.DOC_REQUISITION, id, req.getReqNo(),
                PurchaseApprovalActionEnum.PASS, opinion);
    }

    /** 驳回必须给原因：只写「被拒了」，申请人改单时只能靠猜，来回几次审批就变成走过场 */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void rejectRequisition(Long id, String opinion) {
        PurchaseRequisitionDO req = validateRequisition(id);
        ensureStatus(req, Set.of(STATUS_PENDING), "驳回");
        if (opinion == null || opinion.isBlank()) {
            throw exception(REQUISITION_STATUS_FORBIDDEN, statusLabel(req.getStatus()), "驳回（驳回原因必填）");
        }
        if (reqMapper.updateStatusIfMatch(id, STATUS_PENDING, STATUS_REJECTED) == 0) {
            throw exception(REQUISITION_STATUS_CHANGED, statusLabel(latestStatus(id)));
        }
        markAudit(id, opinion);
        approvalLogHelper.write(PurchaseApprovalActionEnum.DOC_REQUISITION, id, req.getReqNo(),
                PurchaseApprovalActionEnum.REJECT, opinion);
    }

    /**
     * 转采购单
     *
     * 顺序：占位改状态 → 交给 ConvertHelper 建单/回写/留痕，全在一个事务里。
     * 先占位是因为两个采购员同时点按钮时，若先建单后改状态，两张采购单都已落库，
     * 后改状态的那个才失败 —— 脏单据只能人工删，删单又会留下流水与额度痕迹。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long convertToPurchaseOrder(Long id) {
        PurchaseRequisitionDO req = validateRequisition(id);
        ensureStatus(req, Set.of(STATUS_APPROVED), "转采购单");
        if (req.getSupplierId() == null) {
            throw exception(REQUISITION_SUPPLIER_REQUIRED);
        }
        // pur_order.dept_id 是 NOT NULL：在这里拦住，而不是让数据库报 null value in column
        if (req.getDeptId() == null) {
            throw exception(REQUISITION_CONVERT_FAILED, "要货单没有归属门店/部门，请先补全再转采购单");
        }
        if (reqMapper.updateStatusIfMatch(id, STATUS_APPROVED, STATUS_CONVERTED) == 0) {
            throw exception(REQUISITION_STATUS_CHANGED, statusLabel(latestStatus(id)));
        }
        return convertHelper.convert(req);
    }

    // ==================== 读 ====================

    @Override
    public PurchaseRequisitionRespVO getRequisition(Long id) {
        return queryHelper.getRequisition(validateRequisition(id));
    }

    @Override
    public PageResult<PurchaseRequisitionRespVO> getRequisitionPage(PurchaseRequisitionPageReqVO reqVO) {
        // 数据范围收束：要货单是门店提交的，跨店可见等于把别家的订货节奏摊开
        reqVO.setDeptId(DeptScopeUtils.resolveScopeDeptId(reqVO.getDeptId()));
        return queryHelper.getPage(reqVO);
    }

    // ==================== 私有方法 ====================

    private PurchaseRequisitionDO validateRequisition(Long id) {
        PurchaseRequisitionDO req = id == null ? null : reqMapper.selectById(id);
        if (req == null) {
            throw exception(REQUISITION_NOT_EXISTS);
        }
        assertRequisitionDept(req.getDeptId());
        return req;
    }

    /** 要货单详情 / 修改 / 删除共用的门店归属校验，越权转要货单业务错误码 */
    private static void assertRequisitionDept(Long deptId) {
        if (SecurityFrameworkUtils.getLoginUserId() == null) {
            return;
        }
        try {
            DeptScopeUtils.assertSameDept(deptId);
        } catch (IllegalArgumentException e) {
            throw exception(REQUISITION_DEPT_NO_PERMISSION);
        }
    }

    private ProjectDO validateProject(Long projectId) {
        ProjectDO project = projectId == null ? null : projectMapper.selectById(projectId);
        if (project == null) {
            throw exception(REQUISITION_PROJECT_NOT_EXISTS);
        }
        return project;
    }

    /** 停用（status=1）的供应商不能用于新单，与采购单的校验口径一致 */
    private void validateSupplier(Long supplierId) {
        SupplierDO supplier = supplierId == null ? null : supplierMapper.selectById(supplierId);
        if (supplier == null || Integer.valueOf(1).equals(supplier.getStatus())) {
            throw exception(REQUISITION_SUPPLIER_NOT_EXISTS);
        }
    }

    /** 归属部门：前端没传就用登录人部门（pur_order.dept_id 非空，能补就补） */
    private Long resolveDeptId(Long provided) {
        return provided != null ? provided : SecurityFrameworkUtils.getLoginUserDeptId();
    }

    /** 逐行校验并算金额：产品必须存在且启用，否则等转采购单时才炸，现场已经白等半天 */
    private List<PurchaseRequisitionItemDO> buildItems(List<PurchaseRequisitionSaveReqVO.Item> items) {
        if (items == null || items.isEmpty()) {
            throw exception(REQUISITION_ITEM_EMPTY);
        }
        Set<Long> productIds = items.stream().map(PurchaseRequisitionSaveReqVO.Item::getProductId)
                .filter(Objects::nonNull).collect(Collectors.toCollection(HashSet::new));
        Map<Long, ProductDO> productMap = productIds.isEmpty() ? Map.of()
                : productMapper.selectByIds(productIds).stream()
                        .collect(Collectors.toMap(ProductDO::getId, Function.identity(), (a, b) -> a));

        List<PurchaseRequisitionItemDO> result = new ArrayList<>(items.size());
        for (PurchaseRequisitionSaveReqVO.Item item : items) {
            ProductDO product = item.getProductId() == null ? null : productMap.get(item.getProductId());
            if (product == null || !Integer.valueOf(0).equals(product.getStatus())) {
                throw exception(REQUISITION_PRODUCT_INVALID,
                        item.getProductId() == null ? "空" : String.valueOf(item.getProductId()));
            }
            int quantity = item.getQuantity() == null ? 1 : item.getQuantity();
            if (quantity < 1) {
                throw exception(REQUISITION_QUANTITY_INVALID);
            }
            BigDecimal price = item.getExpectPrice() == null ? ZERO : item.getExpectPrice();
            if (price.signum() < 0) {
                throw exception(REQUISITION_PRICE_INVALID);
            }
            price = price.setScale(2, RoundingMode.HALF_UP);

            PurchaseRequisitionItemDO row = new PurchaseRequisitionItemDO();
            row.setProductId(product.getId());
            row.setQuantity(quantity);
            row.setExpectPrice(price);
            row.setAmount(price.multiply(BigDecimal.valueOf(quantity)).setScale(2, RoundingMode.HALF_UP));
            row.setRemark(clip(item.getRemark(), REMARK_MAX_LENGTH));
            result.add(row);
        }
        return result;
    }

    /** 单号：YL + yyyyMMdd + 4 位当日序号，必须在本事务内调用（带 FOR UPDATE） */
    private String nextReqNo() {
        String prefix = REQ_NO_PREFIX + LocalDate.now().format(DATE_FMT);
        PurchaseRequisitionDO last = reqMapper.selectLastByReqNoPrefix(prefix);
        int seq = 1;
        if (last != null && last.getReqNo() != null && last.getReqNo().length() > prefix.length()) {
            try {
                seq = Integer.parseInt(last.getReqNo().substring(prefix.length())) + 1;
            } catch (NumberFormatException e) {
                log.warn("[nextReqNo][单号后缀非数字，重置序号] reqNo={}", last.getReqNo());
            }
        }
        if (seq > 9999) {
            log.error("[nextReqNo][当日要货单号已用尽] prefix={}", prefix);
            throw exception(REQUISITION_NO_CONFLICT);
        }
        return prefix + String.format("%04d", seq);
    }

    private void markAudit(Long id, String opinion) {
        PurchaseRequisitionDO updateObj = new PurchaseRequisitionDO();
        updateObj.setId(id);
        updateObj.setApproverId(SecurityFrameworkUtils.getLoginUserId());
        updateObj.setApproveTime(LocalDateTime.now());
        updateObj.setApproveOpinion(clip(opinion, REMARK_MAX_LENGTH));
        reqMapper.updateById(updateObj);
    }

    private void ensureStatus(PurchaseRequisitionDO req, Set<Integer> allowed, String action) {
        Integer status = req.getStatus();
        if (status == null || !allowed.contains(status)) {
            throw exception(REQUISITION_STATUS_FORBIDDEN, statusLabel(status), action);
        }
    }

    private Integer latestStatus(Long id) {
        PurchaseRequisitionDO latest = reqMapper.selectById(id);
        return latest == null ? null : latest.getStatus();
    }

    static String statusLabel(Integer status) {
        if (status == null) {
            return "未知";
        }
        return STATUS_LABELS.getOrDefault(status, "未知(" + status + ")");
    }

    private static String clip(String text, int maxLength) {
        if (text == null) {
            return null;
        }
        return text.length() <= maxLength ? text : text.substring(0, maxLength);
    }

}
