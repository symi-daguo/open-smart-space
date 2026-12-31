/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.iot;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.saas.framework.mybatis.JsonbTypeHandler;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 场景下发记录 DO（审计凭据）
 *
 * 核心约束：**一行写下去就不再改内容，只允许「执行前 → 执行后」回填一次结果**。
 *   - 创建时：payload 定稿（变量已替换），status=0 待下发；
 *   - 执行中：status=1（这条状态不落库也可以，落库只是为了前端刷新时能显示「进行中」）；
 *   - 执行完：一次性回填 result / 三个计数 / status / finishedAt，此后不可再改。
 * 所以本 DO 没有 delete 接口，业务上也永远不调用 deleteById —— 删了就没法回答
 * 「上周三那次回家模式到底发出去没有、哪条失败了」。
 * 重试不是改这条记录，而是新建一条并在 remark 里写「重试自 #原id」，两条都要留得住。
 *
 * 列名 "operator" 在 PostgreSQL 里是保留字（OPERATOR(schema.op) 语法），
 * 直接拼进 SQL 会语法错误，所以这里用 @TableField 显式带上双引号。
 */
@TableName(value = "iot_dispatch", autoResultMap = true)
@Data
@EqualsAndHashCode(callSuper = true)
public class DispatchDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 场景编号（不做外键：场景可能被停用，但历史下发记录必须留得住） */
    private Long sceneId;

    /** HA 实例编号（跨模块只用 id 引用，不 join iot_ha_instance） */
    private Long instanceId;

    /** 下发到哪个项目（可空：门店级/公司级下发不挂项目） */
    private Long projectId;

    /** 实际下发的动作（变量已替换），JSON 字符串，创建后不可改 */
    @TableField(typeHandler = JsonbTypeHandler.class)
    private String payload;

    /** 0 待下发 1 下发中 2 成功 3 部分失败 4 全部失败 */
    private Integer status;

    private Integer totalActions;
    private Integer successActions;
    private Integer failedActions;

    /** 每条动作的执行结果 [{"entityId":"...","success":true,"error":null,"costMs":120}] */
    @TableField(typeHandler = JsonbTypeHandler.class)
    private String result;

    /** 汇总错误信息（第一条失败原因 + 失败条数），最长 1024 */
    private String errorMsg;

    /** 操作人（登录用户名/编号），BaseDO 的 creator 是 id，这里存可读的操作人 */
    @TableField("\"operator\"")
    private String operator;

    /** 备注：重试时写「重试自 #原id」，便于人工追溯来源 */
    private String remark;

    private LocalDateTime dispatchedAt;
    private LocalDateTime finishedAt;

}
