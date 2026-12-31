/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.aftersale;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import org.apache.ibatis.type.Alias;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 售后工单流转日志 DO（只增不改）
 *
 * 表和 StockFlowDO 一样是「瘦表」：没有 updater / update_time / deleted，
 * 所以不继承 TenantBaseDO。日志一旦写入不允许改 —— 纠纷复盘时它的可信度就来自这里。
 *
 * tenant_id 由租户拦截器在 insert 时补上，这里留字段只是为了读取时能拿到值。
 */
@TableName("crm_aftersale_log")
@Alias("CrmAftersaleLogDO")
@Data
public class AftersaleLogDO implements Serializable {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long tenantId;
    private Long ticketId;

    /** create / assign / accept / arrive / finish / close / reject / cancel */
    private String action;
    private Integer fromStatus;
    private Integer toStatus;

    /** 操作人编号，BaseDO 的 creator 是字符串，这里用数值便于按人筛选 */
    private Long operatorId;
    private String remark;

    private LocalDateTime createTime;

}
