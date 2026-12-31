/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.iot;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * HA 实例的账号级授权 DO
 *
 * 一行 = 「某个账号」对「某台 HA 实例」的一个授权级别。
 *
 * 为什么挂在实例上而不是项目上：
 *   一个项目可能装多台 HA（不同楼层、不同区），按项目授权控制不到这个粒度；
 *   而「示例门店只能给本地师傅看」这种需求，本质是「哪台设备的数据谁能看」，
 *   设备归属的最细粒度就是实例。按项目批量授权由 GrantBatchReqVO.projectId 补足。
 *
 * grant_level：1 查看 / 2 控制 / 3 管理，级别是「包含关系」——
 *   2 一定包含 1，3 一定包含 2。所以判权限时用 >= 比较，不要写成 == 匹配。
 *   用 Integer 而不是枚举：grant_level 在库里是 smallint，MP 对 smallint 的枚举映射要额外配
 *   typeHandler，为三个值配一整套映射不划算，也容易和别的模块的枚举约定打架。
 *
 * expire_time 为空 = 长期有效。临时授权（施工期给外包师傅开两周）填具体时间，
 * 到期后行还在，只是不再参与权限计算 —— 保留行是为了让「谁曾经有过权限」可追溯。
 */
@TableName("iot_instance_grant")
@Data
@EqualsAndHashCode(callSuper = true)
public class InstanceGrantDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    @Schema(description = "HA 实例编号")
    private Long instanceId;

    @Schema(description = "被授权的账号编号（system_users.id）")
    private Long userId;

    @Schema(description = "授权级别：1 查看 2 控制 3 管理")
    private Integer grantLevel;

    @Schema(description = "授权到期时间，为空表示长期有效")
    private LocalDateTime expireTime;

    @Schema(description = "备注，如「值班师傅，施工期临时」")
    private String remark;

}
