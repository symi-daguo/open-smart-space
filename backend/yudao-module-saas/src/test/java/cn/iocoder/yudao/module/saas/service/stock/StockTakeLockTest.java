package cn.iocoder.yudao.module.saas.service.stock;

import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockTakeQtySaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockTakeDO;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockTakeItemMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockTakeMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.Collections;
import java.util.List;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 盘点录入与审核并发：两侧都走 selectByIdForUpdate（SELECT ... FOR UPDATE），
 * 后到方必须等先到方提交，审核读到的才是最终明细。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class StockTakeLockTest {

    private static final Long TAKE_ID = 200L;

    @Mock
    private StockTakeMapper takeMapper;
    @Mock
    private StockTakeItemMapper itemMapper;

    @InjectMocks
    private StockTakeServiceImpl service;

    @Test
    @DisplayName("录入实盘：必须先用行锁读取盘点单")
    void saveActualQtyUsesRowLock() {
        StockTakeDO take = new StockTakeDO();
        take.setId(TAKE_ID);
        take.setStatus(StockTakeServiceImpl.STATUS_COUNTING);
        when(takeMapper.selectByIdForUpdate(TAKE_ID)).thenReturn(take);
        when(itemMapper.selectListByTakeId(TAKE_ID)).thenReturn(Collections.emptyList());

        StockTakeQtySaveReqVO reqVO = new StockTakeQtySaveReqVO();
        reqVO.setTakeId(TAKE_ID);
        reqVO.setItems(List.of());
        service.saveActualQty(reqVO);

        verify(takeMapper).selectByIdForUpdate(TAKE_ID);
        verify(takeMapper, never()).selectById(anyLong());
    }
}
