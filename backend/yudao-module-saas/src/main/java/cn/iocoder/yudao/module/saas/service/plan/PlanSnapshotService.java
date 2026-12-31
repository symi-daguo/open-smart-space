/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.plan;

import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanSnapshotSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanSnapshotSaveRespVO;

/**
 * 方案设计器整层快照保存（乐观锁 + 增量事务提交）。
 */
public interface PlanSnapshotService {

    /**
     * 保存整层快照。
     *
     * <p>事务语义：方案存在且可访问 → expectedRevision 与当前版本原子比对 →
     * 户型图 / 房间 / 墙 / 门窗 / 点位增量 upsert（clientId→id 回填）→ 显式删除 →
     * 方案版本号 +1。任一环节失败整笔回滚，不落半成品。
     *
     * @param reqVO 快照请求（含方案编号、期望版本号、增量与删除列表）
     * @return 保存后的最新版本号与 clientId → 新建行 id 映射
     */
    PlanSnapshotSaveRespVO saveSnapshot(PlanSnapshotSaveReqVO reqVO);
}
