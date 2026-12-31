/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 实例授权 新增/修改 Request VO")
@Data
public class GrantSaveReqVO {

    @Schema(description = "编号，修改时必填", example = "1024")
    private Long id;

    /**
     * 新建必填，修改时可空。
     *
     * 修改接口的语义是「只改级别 / 到期 / 备注」—— 前端的行内改级别、编辑弹窗都只提交这几个字段，
     * 不带实例和账号。这里不挂 @NotNull，让 Service 按「传了才改」处理；
     * 新建时缺实例由 Service 兜底报错。
     */
    @Schema(description = "HA 实例编号，新建必填，修改可不传", example = "1")
    private Long instanceId;

    /**
     * 不加 @NotNull：没选账号要报 GRANT_USER_REQUIRED（「请选择要授权的账号」），
     * 让 Service 统一抛业务码，前端的提示文案才和别处一致。
     */
    @Schema(description = "被授权的账号编号，新建必填，修改可不传", example = "2")
    private Long userId;

    @Schema(description = "授权级别：1 查看 2 控制 3 管理", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "请选择授权级别")
    private Integer grantLevel;

    @Schema(description = "到期时间，为空表示长期有效", example = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime expireTime;

    @Schema(description = "备注", example = "值班师傅")
    private String remark;

}
