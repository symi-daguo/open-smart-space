package cn.iocoder.yudao.module.saas.dal.mysql.product;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.BrandDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface SaasBrandMapper extends BaseMapperX<BrandDO> {

    default List<BrandDO> selectListOrdered() {
        return selectList(new LambdaQueryWrapperX<BrandDO>()
                .orderByAsc(BrandDO::getSort)
                .orderByAsc(BrandDO::getId));
    }
}
