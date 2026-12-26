package cn.iocoder.yudao.module.saas.dal.dataobject.product;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 产品结构化规格参数行 DO
 */
@TableName("prd_product_spec")
@Data
@EqualsAndHashCode(callSuper = true)
public class ProductSpecDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long productId;

    private String specName;

    private String specValue;

    private String unit;

    private Integer sort;
}