/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo.space3d;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * 空间场景列表响应 VO（spec §5 /scene/list）
 *
 * 结构：{sceneKey, name, nativeTarget, actionCount, actions[],
 * binding:null|{sceneId,nativeEntityId,revision}, unmapped:[{objectId,name}]}
 */
@Data
@Schema(description = "空间场景绑定")
public class SpaceSceneRespVO {

    @Schema(description = "记录编号")
    private Long id;

    @Schema(description = "所属空间包编号")
    private Long packageId;

    @Schema(description = "包内场景标识")
    private String sceneKey;

    @Schema(description = "场景显示名")
    private String name;

    @Schema(description = "原生场景实体目标（scene.xxx），未绑原生为空")
    private String nativeTarget;

    @Schema(description = "场景动作条数")
    private Integer actionCount;

    @Schema(description = "manifest 原始动作列表")
    private List<Map<String, Object>> actions;

    @Schema(description = "绑定信息；未绑定为 null")
    private Binding binding;

    @Schema(description = "未绑定、无法执行的对象列表")
    private List<Map<String, Object>> unmapped;

    @Schema(description = "绑定的本地场景编号（binding 冗余平铺）")
    private Long sceneId;

    @Schema(description = "HA 原生场景实体 ID（binding 冗余平铺）")
    private String nativeEntityId;

    @Schema(description = "乐观锁版本号（binding 冗余平铺）")
    private Integer revision;

    @Schema(description = "是否已绑定（本地场景或原生实体任一）")
    private Boolean bound;

    /** 场景绑定嵌套对象 */
    @Data
    @Schema(description = "场景绑定信息")
    public static class Binding {

        @Schema(description = "本地场景编号")
        private Long sceneId;

        @Schema(description = "HA 原生场景实体 ID")
        private String nativeEntityId;

        @Schema(description = "乐观锁版本号")
        private Integer revision;
    }
}
