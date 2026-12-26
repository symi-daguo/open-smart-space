package cn.iocoder.yudao.module.saas.dal.mysql.reception;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.reception.RequirementDO;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface RequirementMapper extends BaseMapperX<RequirementDO> {

    default RequirementDO selectByReceptionId(Long receptionId) {
        return selectOne(new LambdaQueryWrapperX<RequirementDO>()
                .eq(RequirementDO::getReceptionId, receptionId)
                .last("LIMIT 1"));
    }
}