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
 * 部署空间 DO（项目下的城市 / 楼栋 / 楼层 / 房间）
 *
 * 一棵自引用树，parent_id = 0 为根（一般就是「城市」）。
 * 为什么不用「城市表 + 房间表」两张表：
 *   ① 智能空间项目的层级不固定 —— 单店是「城市 → 房间」，连锁是「城市 → 商场 → 楼层 → 店铺」；
 *   ② 深度用 level 表达、子树用 path 前缀匹配，不用递归 CTE；
 *   ③ 以后加「园区」「区域」只是多一个 space_type 枚举值，不动表结构。
 *
 * 两个派生字段是「写的时候维护、读的时候直接用」，绝不能让它俩漂移：
 *   path  —— 物化路径，形如 /100/205/301/，自己也在里面，结尾一定带斜杠；
 *   level —— 从 1 开始，等于 path 里 id 的段数。
 * 具体维护规则见 SpaceServiceImpl#buildPath / #updateSpace。
 *
 * 注意 name 的唯一键是 (tenant_id, project_id, parent_id, name)：
 * 不同项目可以有各自的「客厅」，同一父级下不行。
 */
@TableName("iot_space")
@Data
@EqualsAndHashCode(callSuper = true)
public class SpaceDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 所属项目 prj_project.id，空间不能跨项目复用 */
    private Long projectId;

    /** 上级空间；0 表示根节点（城市级） */
    private Long parentId;

    /** 空间名称，同一项目同一父级下唯一，如「客厅」 */
    private String name;

    /** 1 城市 2 楼栋 3 楼层 4 房间 9 其他 */
    private Integer spaceType;

    /** 物化路径 /1/5/12/，查子树用 path LIKE '/1/5/%' */
    private String path;

    /** 层级，从 1 开始，最多 5 层 */
    private Integer level;

    /** 同级排序，小的在前 */
    private Integer sort;

    private String remark;

}
