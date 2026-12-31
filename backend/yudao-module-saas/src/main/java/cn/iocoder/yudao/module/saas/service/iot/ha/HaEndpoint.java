/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot.ha;

/**
 * HA 实例连接信息（下发时只需要这三个字段）
 *
 * 为什么单独抽一个 record，而不是直接依赖 HaInstanceDO：
 *   1. 场景模块只读「地址 + 令牌」，不该把整张实例表的字段带进下发链路，
 *      万一实例模块以后加字段、改字段名，下发这边不受影响；
 *   2. 令牌是敏感信息，用一个只带必要字段的小对象传递，顺手降低被日志打印出去的风险。
 *
 * 关于 instanceId：
 *   虚拟通道（{@code virtual://}）写的是 {@code iot_device}，而这张表的唯一口径是
 *   {@code (instance_id, entity_id)} —— 同一租户的多个实例可以含同一个 entity_id。
 *   只按 entity_id 定位会「点 A 实例的灯，亮 B 实例的灯」。
 *   所以这里把 instanceId 一并带下去；为 null 时虚拟执行器退化为「只按 entity_id 定位」，
 *   兼容不经过实例解析的旧调用路径。
 */
public record HaEndpoint(String baseUrl, String token, Long instanceId) {
}
