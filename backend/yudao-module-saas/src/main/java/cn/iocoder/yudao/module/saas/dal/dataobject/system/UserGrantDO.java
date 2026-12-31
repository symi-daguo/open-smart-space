/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.system;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 员工个体授权 DO
 *
 * 一行 = 「某个员工」对「某个按钮权限」的额外授予（grant_type=1）或显式拒绝（grant_type=2）。
 *
 * <h3>为什么表名是 system_ 前缀，DO 却在 saas 模块</h3>
 * 表名带 system_ 是沿用底座的命名域（菜单、用户、角色都是 system_*），
 * 但这张表是本仓库自研的、底座不认识它 —— 所以 DO/Mapper/Service 全部放在 saas 模块，
 * 底座的 yudao-module-system 只通过 {@code UserGrantPermissionSpi} 读快照，一行数据模型都不碰。
 *
 * <h3>为什么继承 TenantBaseDO</h3>
 * 授权天然是租户内的：A 公司的店长配置不能影响 B 公司。继承之后
 * {@code TenantLineInnerInterceptor} 会自动补 tenant_id，业务代码里不手写租户条件。
 *
 * <h3>几个字段的约定</h3>
 * <ul>
 *   <li>grant_type：1 额外授予 / 2 显式拒绝。用 Integer 不用枚举，理由同 InstanceGrantDO：
 *       smallint + MP 枚举映射要额外配 typeHandler，为两个值不划算。</li>
 *   <li>expire_time：为空 = 永久。到期后行还在、只是不再参与权限计算，
 *       保留行是为了「谁曾经有过这个权限」可追溯。</li>
 *   <li>reason：授权原因，审计用。强制必填（在 VO 上校验），
 *       因为半年后没人记得「当时为什么给他开财务报表」。</li>
 * </ul>
 */
@TableName("system_user_grant")
@Data
@EqualsAndHashCode(callSuper = true)
public class UserGrantDO extends TenantBaseDO {

    /** 授权类型：额外授予 */
    public static final Integer GRANT_TYPE_EXTRA = 1;
    /** 授权类型：显式拒绝 */
    public static final Integer GRANT_TYPE_DENY = 2;

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    @Schema(description = "被授权的员工编号（system_users.id）")
    private Long userId;

    @Schema(description = "权限点编号（system_menu.id，type=3 按钮）")
    private Long menuId;

    @Schema(description = "授权类型：1 额外授予 2 显式拒绝")
    private Integer grantType;

    @Schema(description = "到期时间，为空表示永久有效")
    private LocalDateTime expireTime;

    @Schema(description = "授权原因，审计用")
    private String reason;

}
