/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.iot;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 展厅投屏与播报配置 DO
 *
 * <p>一个租户一行：门店展厅通常只有一套电视 + 一套播报设备。
 *
 * <p><b>为什么不在后端装 adb</b>：后端跑在容器里，既没有 adb 二进制，
 * 也访问不到门店局域网。而 HA 有 androidtv 集成，提供 {@code androidtv.adb_command}，
 * 通过 HA 下发 adb 命令和开一盏灯是同一条通路 —— 前提是这台电视在 HA 里已经
 * 配成 androidtv 集成（电视上开一次 ADB 调试，IP 填在 HA 里）。
 */
@TableName("iot_hall_config")
@Data
@EqualsAndHashCode(callSuper = true)
public class HallConfigDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 用哪个 HA 实例下发；空则取该租户第一个可用实例 */
    private Long instanceId;

    /** 电视实体，如 media_player.shou_ting_dian_shi（androidtv 集成生成） */
    private String tvEntityId;

    /** 播报设备实体：智能音箱，或支持 TTS 的电视 */
    private String ttsEntityId;

    /** TTS 服务域：厂商 TTS 集成域 / tts（HA 通用） */
    private String ttsDomain;

    /** TTS 服务名：智能音箱服务名 / speak（HA 通用） */
    private String ttsService;

    /** 文本参数名：部分智能音箱用 text，HA 通用 tts.speak 用 message */
    private String ttsParam;

    /** 演示页地址模板，{planId} 会被替换；留空则用平台地址拼接 */
    private String castUrl;

    /** 0 停用 1 启用 */
    private Integer enabled;

    private String remark;
}
