/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot.hall;

import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.HallCastReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.HallCastRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.HallConfigSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.HallConfigDO;

/**
 * 展厅投屏演示 Service
 *
 * <p>做两件事，都通过 HA 下发，不直连电视：
 * <ol>
 *   <li>让电视打开演示页全屏（{@code androidtv.adb_command}）；</li>
 *   <li>让电视/智能音箱把讲解词播出来（可配的 TTS 服务）。</li>
 * </ol>
 */
public interface HallCastService {

    /** 取当前租户的配置；没有则返回 null（前端据此提示「还没配」） */
    HallConfigDO getConfig();

    /** 保存配置（一租户一行，有则更新无则新建） */
    Long saveConfig(HallConfigSaveReqVO reqVO);

    /** 投屏并播报 */
    HallCastRespVO cast(HallCastReqVO reqVO);
}
