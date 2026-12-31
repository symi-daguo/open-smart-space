/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.purchase;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockChangeReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.purchase.PurchaseOrderDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.purchase.PurchaseOrderItemDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.WarehouseDO;
import cn.iocoder.yudao.module.saas.dal.mysql.purchase.PurchaseOrderItemMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.purchase.PurchaseOrderMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.WarehouseMapper;
import cn.iocoder.yudao.module.saas.service.stock.StockService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.util.List;

import static cn.iocoder.yudao.module.saas.purchase.PurchaseErrorCode.ORDER_WAREHOUSE_REQUIRED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 采购「标记入库」→ 库存流水 的单元测试
 *
 * 为什么必须有这组测试：
 *   修复前 updateOrderStatus(4) 只改采购单状态，一行库存都没动，
 *   结果运行库里 10 张入库单对应 0 条库存流水、received_qty 全是 0 —— 4.98 万的货在系统里不存在。
 *   这个 bug 编译器发现不了（代码本身没有语法错误），只能靠断言「入库后到底写了什么」来守住。
 *
 * 不连数据库：Mapper 与 StockService 全部 mock，只验证本类编排是否正确 ——
 *   每行是否都调了 stockIn、传参对不对（来源类型/单号/成本价/仓库）、
 *   received_qty 有没有回写、已收满的行会不会重复入库。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PurchaseOrderStockInTest {

    private static final Long ORDER_ID = 100L;
    private static final Long WAREHOUSE_ID = 10L;
    private static final String ORDER_NO = "CG202610290001";

    @Mock
    private PurchaseOrderMapper orderMapper;
    @Mock
    private PurchaseOrderItemMapper itemMapper;
    @Mock
    private WarehouseMapper warehouseMapper;
    @Mock
    private StockService stockService;
    @Mock
    private cn.iocoder.yudao.module.saas.dal.mysql.product.ProductMapper productMapper;
    @Mock
    private StockBatchService stockBatchService;

    @InjectMocks
    private PurchaseOrderServiceImpl service;

    // ==================== 正常路径 ====================

    @Test
    @DisplayName("标记入库：每行都写库存流水，并回写 received_qty")
    void instockWritesStockForEveryItem() {
        mockOrder(PurchaseOrderServiceImpl.STATUS_APPROVED, WAREHOUSE_ID);
        when(itemMapper.selectListByOrderId(ORDER_ID)).thenReturn(List.of(
                item(1L, 1001L, 10, 0, "158.00"),
                item(2L, 1002L, 5, 0, "208.00")));

        service.updateOrderStatus(ORDER_ID, PurchaseOrderServiceImpl.STATUS_INSTOCK);

        // 两条明细 → 两次入库调用
        ArgumentCaptor<StockChangeReqVO> captor = ArgumentCaptor.forClass(StockChangeReqVO.class);
        verify(stockService, times(2)).stockIn(captor.capture());
        List<StockChangeReqVO> reqs = captor.getAllValues();

        StockChangeReqVO first = reqs.get(0);
        assertEquals(WAREHOUSE_ID, first.getWarehouseId(), "入库仓应取采购单上的仓库");
        assertEquals(1001L, first.getProductId());
        assertEquals(10, first.getQuantity(), "入库量应等于订购量");
        assertEquals(0, new BigDecimal("158.00").compareTo(first.getCostPrice()), "成本价应取采购单价");
        assertEquals(ORDER_NO, first.getBizNo(), "来源单号必须是采购单号，否则流水挂不回采购单");
        assertEquals(StockService.SOURCE_TYPE_PURCHASE, first.getSourceType(), "来源类型必须是采购");

        StockChangeReqVO second = reqs.get(1);
        assertEquals(1002L, second.getProductId());
        assertEquals(5, second.getQuantity());

        // received_qty 回写：两条都要写，值等于入库量
        ArgumentCaptor<PurchaseOrderItemDO> itemCaptor = ArgumentCaptor.forClass(PurchaseOrderItemDO.class);
        verify(itemMapper, times(2)).updateById(itemCaptor.capture());
        assertEquals(10, itemCaptor.getAllValues().get(0).getReceivedQty());
        assertEquals(5, itemCaptor.getAllValues().get(1).getReceivedQty());

        // 状态靠「条件更新占位」推进：3 → 4，且必须在动库存之前
        verify(orderMapper).updateStatusIfMatch(ORDER_ID, PurchaseOrderServiceImpl.STATUS_APPROVED,
                PurchaseOrderServiceImpl.STATUS_INSTOCK);
        org.mockito.InOrder inOrder = org.mockito.Mockito.inOrder(orderMapper, stockService);
        inOrder.verify(orderMapper).updateStatusIfMatch(anyLong(), anyInt(), anyInt());
        inOrder.verify(stockService, times(2)).stockIn(any());
        // 占位之后不许再用盲 updateById（那会在并发下互相覆盖，看不出重复入库）
        verify(orderMapper, never()).updateById(any(PurchaseOrderDO.class));
    }

    @Test
    @DisplayName("采购单没指定仓库：落默认仓")
    void instockFallsBackToDefaultWarehouse() {
        mockOrder(PurchaseOrderServiceImpl.STATUS_APPROVED, null);
        when(itemMapper.selectListByOrderId(ORDER_ID)).thenReturn(List.of(item(1L, 1001L, 3, 0, "10.00")));
        WarehouseDO defaultWarehouse = new WarehouseDO();
        defaultWarehouse.setId(7L);
        when(warehouseMapper.selectDefault()).thenReturn(defaultWarehouse);

        service.updateOrderStatus(ORDER_ID, PurchaseOrderServiceImpl.STATUS_INSTOCK);

        ArgumentCaptor<StockChangeReqVO> captor = ArgumentCaptor.forClass(StockChangeReqVO.class);
        verify(stockService).stockIn(captor.capture());
        assertEquals(7L, captor.getValue().getWarehouseId());
    }

    @Test
    @DisplayName("分批入库：只入剩余量，received_qty 累加到订购量")
    void instockOnlyReceivesRemainingQuantity() {
        mockOrder(PurchaseOrderServiceImpl.STATUS_APPROVED, WAREHOUSE_ID);
        when(itemMapper.selectListByOrderId(ORDER_ID)).thenReturn(List.of(item(1L, 1001L, 10, 4, "10.00")));

        service.updateOrderStatus(ORDER_ID, PurchaseOrderServiceImpl.STATUS_INSTOCK);

        ArgumentCaptor<StockChangeReqVO> captor = ArgumentCaptor.forClass(StockChangeReqVO.class);
        verify(stockService).stockIn(captor.capture());
        assertEquals(6, captor.getValue().getQuantity(), "已收 4 件，本次只该入 6 件");

        ArgumentCaptor<PurchaseOrderItemDO> itemCaptor = ArgumentCaptor.forClass(PurchaseOrderItemDO.class);
        verify(itemMapper).updateById(itemCaptor.capture());
        assertEquals(10, itemCaptor.getValue().getReceivedQty(), "4 + 6 = 10");
    }

    // ==================== 幂等 ====================

    @Test
    @DisplayName("幂等：已收满的行不再产生第二次流水")
    void instockSkipsAlreadyReceivedItems() {
        mockOrder(PurchaseOrderServiceImpl.STATUS_APPROVED, WAREHOUSE_ID);
        when(itemMapper.selectListByOrderId(ORDER_ID)).thenReturn(List.of(
                item(1L, 1001L, 10, 10, "158.00"),
                item(2L, 1002L, 5, 5, "208.00")));

        service.updateOrderStatus(ORDER_ID, PurchaseOrderServiceImpl.STATUS_INSTOCK);

        verify(stockService, never()).stockIn(any());
        verify(itemMapper, never()).updateById(any(PurchaseOrderItemDO.class));
        // 状态照样推进，避免单据卡在已审核
        verify(orderMapper).updateStatusIfMatch(anyLong(), anyInt(), anyInt());
    }

    @Test
    @DisplayName("幂等：已入库(4)的单再点一次入库被状态机拦住，不会重复记流水")
    void instockRejectsSecondAudit() {
        mockOrder(PurchaseOrderServiceImpl.STATUS_INSTOCK, WAREHOUSE_ID);

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.updateOrderStatus(ORDER_ID, PurchaseOrderServiceImpl.STATUS_INSTOCK));
        assertEquals(1_100_007_110, ex.getCode(), "应报「只有已审核的采购单可以标记入库」");
        verify(stockService, never()).stockIn(any());
    }

    @Test
    @DisplayName("并发：没抢到状态占位就不入库（防双倍入库）")
    void instockDoesNotReceiveWhenPlaceholderFails() {
        mockOrder(PurchaseOrderServiceImpl.STATUS_APPROVED, WAREHOUSE_ID);
        when(itemMapper.selectListByOrderId(ORDER_ID)).thenReturn(List.of(item(1L, 1001L, 10, 0, "158.00")));
        // 另一个线程已经把 3 改成 4：本次条件更新影响 0 行
        when(orderMapper.updateStatusIfMatch(anyLong(), anyInt(), anyInt())).thenReturn(0);
        // 第一次读到 3（能通过 Java 预检查，走到占位那一步），失败后重读才拿到 4
        when(orderMapper.selectById(ORDER_ID))
                .thenReturn(order(PurchaseOrderServiceImpl.STATUS_APPROVED, WAREHOUSE_ID),
                        order(PurchaseOrderServiceImpl.STATUS_INSTOCK, WAREHOUSE_ID));

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.updateOrderStatus(ORDER_ID, PurchaseOrderServiceImpl.STATUS_INSTOCK));

        assertEquals(1_100_007_110, ex.getCode(), "应报「只有已审核的采购单可以标记入库」");
        // 核心断言：抢位失败绝不能去动库存，否则两张并发就加两倍
        verify(stockService, never()).stockIn(any());
        verify(itemMapper, never()).updateById(any(PurchaseOrderItemDO.class));
    }

    @Test
    @DisplayName("并发：入库与取消同时发生，取消方抢不到状态就不能覆盖")
    void cancelFailsWhenStatusChangedByConcurrentInstock() {
        mockOrder(PurchaseOrderServiceImpl.STATUS_APPROVED, WAREHOUSE_ID);
        // 已审核 → 已取消 是合法流转，能走到条件更新
        // 但另一个线程已经把它改成 4，本次条件更新影响 0 行
        when(orderMapper.updateStatusIfMatch(anyLong(), anyInt(), anyInt())).thenReturn(0);
        // 第一次读到 3（取消是合法流转，能走到条件更新），失败后重读才拿到 4
        when(orderMapper.selectById(ORDER_ID))
                .thenReturn(order(PurchaseOrderServiceImpl.STATUS_APPROVED, WAREHOUSE_ID),
                        order(PurchaseOrderServiceImpl.STATUS_INSTOCK, WAREHOUSE_ID));

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.updateOrderStatus(ORDER_ID, PurchaseOrderServiceImpl.STATUS_CANCELLED));

        assertEquals(1_100_007_114, ex.getCode(), "应报「状态已被他人变更」");
        // 关键：取消失败绝不能顺手把状态写成 5 —— 否则会出现「货已进仓、单子显示已取消」
        verify(orderMapper, never()).updateById(any(PurchaseOrderDO.class));
        verify(stockService, never()).stockIn(any());
    }

    // ==================== 异常路径 ====================

    @Test
    @DisplayName("既没指定仓库也没有默认仓：拒绝入库，不许落假仓库")
    void instockFailsWhenNoWarehouseAtAll() {
        mockOrder(PurchaseOrderServiceImpl.STATUS_APPROVED, null);
        when(itemMapper.selectListByOrderId(ORDER_ID)).thenReturn(List.of(item(1L, 1001L, 1, 0, "1.00")));
        when(warehouseMapper.selectDefault()).thenReturn(null);

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.updateOrderStatus(ORDER_ID, PurchaseOrderServiceImpl.STATUS_INSTOCK));
        assertEquals(ORDER_WAREHOUSE_REQUIRED.getCode(), ex.getCode());
        verify(stockService, never()).stockIn(any());
        // 关键：状态不能变。否则会出现「单据显示已入库、库存没动」——正是修复前的 bug
        verify(orderMapper, never()).updateById(any(PurchaseOrderDO.class));
    }

    @Test
    @DisplayName("库存写入抛异常：整单回滚，状态不推进")
    void instockRollsBackStatusWhenStockFails() {
        mockOrder(PurchaseOrderServiceImpl.STATUS_APPROVED, WAREHOUSE_ID);
        when(itemMapper.selectListByOrderId(ORDER_ID)).thenReturn(List.of(item(1L, 1001L, 1, 0, "1.00")));
        org.mockito.Mockito.doThrow(new ServiceException(1_100_006_100, "库存变更冲突"))
                .when(stockService).stockIn(any());

        assertThrows(ServiceException.class,
                () -> service.updateOrderStatus(ORDER_ID, PurchaseOrderServiceImpl.STATUS_INSTOCK));
        verify(orderMapper, never()).updateById(any(PurchaseOrderDO.class));
        verify(itemMapper, never()).updateById(any(PurchaseOrderItemDO.class));
    }

    // ==================== 工具方法 ====================

    private static PurchaseOrderDO order(int status, Long warehouseId) {
        PurchaseOrderDO order = new PurchaseOrderDO();
        order.setId(ORDER_ID);
        order.setOrderNo(ORDER_NO);
        order.setStatus(status);
        order.setWarehouseId(warehouseId);
        return order;
    }

    private void mockOrder(int status, Long warehouseId) {
        PurchaseOrderDO order = order(status, warehouseId);
        when(orderMapper.selectById(anyLong())).thenReturn(order);
        // 占位成功（影响 1 行）：串行场景的默认前提，并发抢不到的场景单独测
        when(orderMapper.updateStatusIfMatch(anyLong(), anyInt(), anyInt())).thenReturn(1);
        // 这些用例都不是批次产品：产品查询返回空，跳过批次必填校验
        when(productMapper.selectByIds(org.mockito.ArgumentMatchers.anyCollection())).thenReturn(List.of());
    }

    private static PurchaseOrderItemDO item(Long id, Long productId, int quantity, int receivedQty, String price) {
        PurchaseOrderItemDO item = new PurchaseOrderItemDO();
        item.setId(id);
        item.setOrderId(ORDER_ID);
        item.setProductId(productId);
        item.setQuantity(quantity);
        item.setReceivedQty(receivedQty);
        item.setPrice(new BigDecimal(price));
        return item;
    }
}
