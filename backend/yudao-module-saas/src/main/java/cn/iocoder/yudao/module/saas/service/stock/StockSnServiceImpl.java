/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.stock;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockChangeReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockSnInboundReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockSnPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockSnRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockSnTraceRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockSnLogDO;
import cn.iocoder.yudao.module.saas.dal.mysql.customer.CustomerMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.product.ProductMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.project.ProjectMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockSnLogMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.StockDocErrorCode.*;

/**
 * SN 序列号台账 Service 实现
 *
 * 核心约束三条：
 *   1) 管 SN 的产品，入库必须逐个扫码（{@link #inbound} 里数量与 SN 个数强校验）；
 *   2) 出库时 SN 个数必须等于出库数量，且每个 SN 必须是「在库」；
 *   3) 台账不写库存 —— 入库走 {@link StockService#stockIn}，出库由调用方走 stockOut，
 *      这样 SN 台账与库存流水永远同源，不会出现「台账有一件、账上没货」。
 */
@Service
@Validated
@Slf4j
public class StockSnServiceImpl implements StockSnService {

    private static final DateTimeFormatter IN_BIZ_NO_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    /** sn_code 列 varchar(128) */
    private static final int SN_CODE_MAX_LENGTH = 128;
    private static final int REMARK_MAX_LENGTH = 255;

    private static final Map<Integer, String> STATUS_LABELS = Map.of(
            STATUS_IN_STOCK, "在库",
            STATUS_OUT, "已出库",
            STATUS_RETURNED, "已退回",
            STATUS_SCRAPPED, "已报废");

    private static final Map<Integer, String> OUT_TYPE_LABELS = Map.of(
            OUT_TYPE_SALE, "销售出库",
            OUT_TYPE_PROJECT, "项目出货",
            OUT_TYPE_OTHER, "其他出库");

    @Resource
    private StockSnLogMapper stockSnLogMapper;
    @Resource
    private ProductMapper productMapper;
    @Resource
    private CustomerMapper customerMapper;
    @Resource
    private ProjectMapper projectMapper;
    @Resource
    private StockService stockService;
    @Resource
    private WarehouseService warehouseService;

    // ==================== 入库 ====================

    /**
     * SN 入库：校验 → 入库存 → 写台账
     *
     * 顺序是刻意的：先入库存再由 stockIn 做产品/成本校验，最后才写台账。
     * 台账写失败（比如并发扫了同一个码）整批回滚，库存也不会多出来 ——
     * 反过来「先写台账后入库存」时，一旦入库失败，台账里会留下一批永远在库的幽灵 SN。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void inbound(StockSnInboundReqVO reqVO) {
        ProductDO product = reqVO.getProductId() == null ? null : productMapper.selectById(reqVO.getProductId());
        if (product == null) {
            throw exception(SN_PRODUCT_NOT_EXISTS);
        }
        if (!Boolean.TRUE.equals(product.getEnableSn())) {
            throw exception(SN_PRODUCT_NOT_ENABLED, product.getName());
        }
        List<String> codes = normalizeCodes(reqVO.getSnCodes());
        if (codes.size() != nvl(reqVO.getQuantity())) {
            throw exception(SN_INBOUND_COUNT_MISMATCH, codes.size(), nvl(reqVO.getQuantity()));
        }

        // 已存在台账的码直接拒绝：只有「从没入过库」的码才能建台账
        List<StockSnLogDO> exists = stockSnLogMapper.selectListByProductAndCodes(product.getId(), codes);
        if (!exists.isEmpty()) {
            throw exception(SN_ALREADY_EXISTS, exists.get(0).getSnCode());
        }

        warehouseService.validateWarehouseExists(reqVO.getWarehouseId());

        String bizNo = reqVO.getBizNo() != null && !reqVO.getBizNo().isBlank()
                ? reqVO.getBizNo().trim()
                : "RK" + IN_BIZ_NO_FMT.format(LocalDateTime.now());

        StockChangeReqVO changeReq = new StockChangeReqVO();
        changeReq.setWarehouseId(reqVO.getWarehouseId());
        changeReq.setProductId(product.getId());
        changeReq.setBatchNo(trimToNull(reqVO.getBatchNo()));
        changeReq.setQuantity(reqVO.getQuantity());
        changeReq.setCostPrice(reqVO.getCostPrice());
        changeReq.setBizNo(bizNo);
        changeReq.setSourceType(StockService.SOURCE_TYPE_OTHER);
        changeReq.setRemark(buildRemark(reqVO.getRemark(), "SN 扫码入库 " + codes.size() + " 件"));
        stockService.stockIn(changeReq);

        LocalDateTime now = LocalDateTime.now();
        for (String code : codes) {
            StockSnLogDO row = new StockSnLogDO();
            row.setProductId(product.getId());
            row.setSnCode(code);
            row.setWarehouseId(reqVO.getWarehouseId());
            row.setBatchNo(trimToNull(reqVO.getBatchNo()));
            row.setStatus(STATUS_IN_STOCK);
            row.setInBizNo(bizNo);
            row.setInTime(now);
            stockSnLogMapper.insert(row);
        }
        log.info("[inbound][SN 入库 {} 件，产品={}，仓库={}，单据={}]", codes.size(), product.getName(),
                reqVO.getWarehouseId(), bizNo);
    }

    // ==================== 出库 ====================

    /**
     * SN 出库校验 + 标记
     *
     * 由销售单 / 项目出货单在 {@code stockOut} 之后调用，同一个事务。
     * 不管 SN 的产品直接返回：调用方不必为「这批货要不要扫码」写分支，
     * 判断只存在产品资料一处（prd_product.enable_sn）。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void outbound(Long warehouseId, Long productId, int quantity, List<String> snCodes,
                         String outBizNo, int outType, Long customerId, Long projectId, String lineLabel) {
        if (!isSnManaged(productId)) {
            return;
        }
        List<String> codes = normalizeCodes(snCodes);
        if (codes.isEmpty()) {
            throw exception(SN_REQUIRED, lineLabel, quantity);
        }
        if (codes.size() != quantity) {
            throw exception(SN_COUNT_MISMATCH, lineLabel, codes.size(), quantity);
        }

        Map<String, StockSnLogDO> byCode = stockSnLogMapper
                .selectListByProductAndCodes(productId, codes).stream()
                .collect(Collectors.toMap(StockSnLogDO::getSnCode, row -> row, (a, b) -> a));
        // 按请求顺序校验，保证报出来的是「第一个有问题的码」而不是 Map 的遍历顺序
        for (String code : codes) {
            StockSnLogDO row = byCode.get(code);
            if (row == null) {
                throw exception(SN_NOT_EXISTS, code);
            }
            if (!Objects.equals(row.getStatus(), STATUS_IN_STOCK)) {
                throw exception(SN_NOT_IN_STOCK, code, statusLabel(row.getStatus()));
            }
            // SN 所属仓库必须与出库仓库一致：否则 A 仓的码会被记成 B 仓出库，
            // 台账显示 B 仓少了一件、A 仓的一件永远「在库」，账实立刻错位。
            if (!Objects.equals(row.getWarehouseId(), warehouseId)) {
                throw exception(SN_WAREHOUSE_MISMATCH, code,
                        row.getWarehouseId() == null ? "未知" : row.getWarehouseId(), warehouseId);
            }
        }

        LocalDateTime now = LocalDateTime.now();
        for (String code : codes) {
            StockSnLogDO updateObj = new StockSnLogDO();
            updateObj.setId(byCode.get(code).getId());
            updateObj.setStatus(STATUS_OUT);
            updateObj.setOutBizNo(outBizNo);
            updateObj.setOutType(outType);
            updateObj.setOutTime(now);
            updateObj.setCustomerId(customerId);
            updateObj.setProjectId(projectId);
            stockSnLogMapper.updateById(updateObj);
        }
    }

    @Override
    public boolean isSnManaged(Long productId) {
        if (productId == null) {
            return false;
        }
        ProductDO product = productMapper.selectById(productId);
        return product != null && Boolean.TRUE.equals(product.getEnableSn());
    }

    // ==================== 查询 ====================

    @Override
    public PageResult<StockSnRespVO> getSnPage(StockSnPageReqVO reqVO) {
        PageResult<StockSnLogDO> page = stockSnLogMapper.selectPage(reqVO);
        PageResult<StockSnRespVO> result = BeanUtils.toBean(page, StockSnRespVO.class);
        fillNames(page.getList(), result.getList());
        return result;
    }

    @Override
    public StockSnTraceRespVO trace(String snCode) {
        List<StockSnLogDO> rows = stockSnLogMapper.selectListByCode(snCode);
        if (rows.isEmpty()) {
            throw exception(SN_NOT_EXISTS, snCode);
        }
        StockSnLogDO row = rows.get(0);

        StockSnRespVO sn = BeanUtils.toBean(row, StockSnRespVO.class);
        fillNames(List.of(row), List.of(sn));

        StockSnTraceRespVO result = new StockSnTraceRespVO();
        result.setSn(sn);
        result.setNodes(buildNodes(row));
        return result;
    }

    /**
     * 流转节点：入库 → 出库 → 当前状态
     *
     * 台账一行同时记两端（in_* / out_*），所以这里按时间还原成一条时间轴。
     * 只为「已出库」补一个客户/项目节点：出库那一刻才知道货去了谁那里。
     */
    private List<StockSnTraceRespVO.Node> buildNodes(StockSnLogDO row) {
        List<StockSnTraceRespVO.Node> nodes = new ArrayList<>(3);
        if (row.getInTime() != null) {
            StockSnTraceRespVO.Node in = new StockSnTraceRespVO.Node();
            in.setTitle("扫码入库");
            in.setTime(TIME_FMT.format(row.getInTime()));
            in.setBizNo(row.getInBizNo());
            in.setDetail(row.getWarehouseId() == null ? null : "入库仓库 #" + row.getWarehouseId());
            nodes.add(in);
        }
        if (row.getOutTime() != null) {
            StockSnTraceRespVO.Node out = new StockSnTraceRespVO.Node();
            out.setTitle(outTypeLabel(row.getOutType()));
            out.setTime(TIME_FMT.format(row.getOutTime()));
            out.setBizNo(row.getOutBizNo());
            out.setDetail(destination(row));
            nodes.add(out);
        }
        StockSnTraceRespVO.Node current = new StockSnTraceRespVO.Node();
        current.setTitle("当前状态：" + statusLabel(row.getStatus()));
        current.setTime(row.getUpdateTime() == null ? "" : TIME_FMT.format(row.getUpdateTime()));
        current.setDetail(row.getRemark());
        nodes.add(current);
        return nodes;
    }

    private String destination(StockSnLogDO row) {
        if (row.getCustomerId() != null) {
            return "客户 #" + row.getCustomerId();
        }
        if (row.getProjectId() != null) {
            return "项目 #" + row.getProjectId();
        }
        return null;
    }

    /** 一次 IN 查询补齐产品 / 仓库 / 客户 / 项目名，避免逐行查 */
    private void fillNames(List<StockSnLogDO> rows, List<StockSnRespVO> vos) {
        if (rows.isEmpty() || vos.isEmpty()) {
            return;
        }
        Map<Long, String> warehouseNames = warehouseService.getWarehouseList().stream()
                .collect(Collectors.toMap(warehouse -> warehouse.getId(), warehouse -> warehouse.getName(),
                        (a, b) -> a));
        Map<Long, ProductDO> products = loadProducts(rows.stream()
                .map(StockSnLogDO::getProductId).filter(Objects::nonNull).collect(Collectors.toSet()));
        Map<Long, String> customerNames = loadCustomerNames(rows.stream()
                .map(StockSnLogDO::getCustomerId).filter(Objects::nonNull).collect(Collectors.toSet()));
        Map<Long, String> projectNames = loadProjectNames(rows.stream()
                .map(StockSnLogDO::getProjectId).filter(Objects::nonNull).collect(Collectors.toSet()));

        for (int i = 0; i < rows.size(); i++) {
            StockSnLogDO row = rows.get(i);
            StockSnRespVO vo = vos.get(i);
            vo.setStatusLabel(statusLabel(row.getStatus()));
            vo.setOutTypeLabel(row.getOutType() == null ? null : outTypeLabel(row.getOutType()));
            vo.setWarehouseName(warehouseNames.get(row.getWarehouseId()));
            vo.setCustomerName(customerNames.get(row.getCustomerId()));
            vo.setProjectName(projectNames.get(row.getProjectId()));
            ProductDO product = products.get(row.getProductId());
            if (product != null) {
                vo.setProductName(product.getName());
                vo.setProductModel(product.getModel());
            }
        }
    }

    private Map<Long, ProductDO> loadProducts(Collection<Long> productIds) {
        if (productIds == null || productIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, ProductDO> result = new LinkedHashMap<>();
        for (ProductDO product : productMapper.selectList(
                new LambdaQueryWrapperX<ProductDO>().in(ProductDO::getId, productIds))) {
            result.putIfAbsent(product.getId(), product);
        }
        return result;
    }

    private Map<Long, String> loadCustomerNames(Collection<Long> customerIds) {
        if (customerIds == null || customerIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, String> result = new LinkedHashMap<>();
        for (CustomerDO customer : customerMapper.selectList(
                new LambdaQueryWrapperX<CustomerDO>().in(CustomerDO::getId, customerIds))) {
            result.putIfAbsent(customer.getId(), customer.getName());
        }
        return result;
    }

    private Map<Long, String> loadProjectNames(Collection<Long> projectIds) {
        if (projectIds == null || projectIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, String> result = new LinkedHashMap<>();
        for (ProjectDO project : projectMapper.selectList(
                new LambdaQueryWrapperX<ProjectDO>().in(ProjectDO::getId, projectIds))) {
            result.putIfAbsent(project.getId(), project.getName());
        }
        return result;
    }

    // ==================== 小工具 ====================

    /**
     * 规范化 SN 码：去空白、去重
     *
     * 重复直接报错而不是静默去重：一张单里出现两次同一个码，
     * 说明要么扫重了、要么手抖，静默去重会让单据数量与码数悄悄不一致。
     */
    private List<String> normalizeCodes(List<String> rawCodes) {
        Set<String> codes = new LinkedHashSet<>();
        if (rawCodes != null) {
            for (String raw : rawCodes) {
                if (raw == null || raw.isBlank()) {
                    throw exception(SN_CODE_EMPTY);
                }
                String code = raw.trim();
                if (code.length() > SN_CODE_MAX_LENGTH) {
                    throw exception(SN_CODE_EMPTY);
                }
                if (!codes.add(code)) {
                    throw exception(SN_DUPLICATED, code);
                }
            }
        }
        return new ArrayList<>(codes);
    }

    private static String statusLabel(Integer status) {
        if (status == null) {
            return "未知";
        }
        return STATUS_LABELS.getOrDefault(status, "未知(" + status + ")");
    }

    private static String outTypeLabel(Integer outType) {
        if (outType == null) {
            return "出库";
        }
        return OUT_TYPE_LABELS.getOrDefault(outType, "出库");
    }

    private static String trimToNull(String text) {
        return text == null || text.isBlank() ? null : text.trim();
    }

    private static String buildRemark(String remark, String fallback) {
        String base = remark == null || remark.isBlank() ? fallback : remark.trim();
        return base.length() <= REMARK_MAX_LENGTH ? base : base.substring(0, REMARK_MAX_LENGTH);
    }

    private static int nvl(Integer value) {
        return value == null ? 0 : value;
    }

}
