package cn.iocoder.yudao.module.saas.dal.mysql.purchase;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.purchase.PurchaseStockPrepItemDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface PurchaseStockPrepItemMapper extends BaseMapperX<PurchaseStockPrepItemDO> {

    default List<PurchaseStockPrepItemDO> selectListByPrepId(Long prepId) {
        return selectList(new LambdaQueryWrapperX<PurchaseStockPrepItemDO>()
                .eq(PurchaseStockPrepItemDO::getPrepId, prepId)
                .orderByAsc(PurchaseStockPrepItemDO::getId));
    }

    /** 整单替换：先删后插。逻辑删除，保留改动历史 */
    default void deleteByPrepId(Long prepId) {
        delete(new LambdaQueryWrapperX<PurchaseStockPrepItemDO>()
                .eq(PurchaseStockPrepItemDO::getPrepId, prepId));
    }

}
