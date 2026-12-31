/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.screen;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 大屏免登录分享 token（screen_share_token）
 *
 * 一行 = 某个租户的大屏访问凭据。电视端打开 /screen?token=xxx 时，
 * 后端凭 token 定位租户，而不是相信请求头里的 tenant-id。
 * token 由 SecureRandom 生成、不可枚举，可在后台重置。
 */
@TableName("screen_share_token")
@Data
@EqualsAndHashCode(callSuper = true)
public class ScreenShareTokenDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 不可枚举的分享 token */
    private String token;

    /** 是否启用；停用后旧 token 立即失效 */
    private Boolean enabled;

    private String remark;

}
