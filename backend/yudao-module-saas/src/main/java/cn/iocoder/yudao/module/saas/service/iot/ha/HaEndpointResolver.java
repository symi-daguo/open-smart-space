/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot.ha;

/**
 * HA 实例连接信息解析器（SPI）
 *
 * 场景下发只需要知道「这个 instanceId 的 baseUrl 和 token 是什么」，
 * 至于实例存在哪张表、怎么做缓存、令牌要不要解密，都是实例模块的事。
 * 所以这里定一个接口，由实例模块提供实现（当前实现：`HaInstanceServiceImpl#resolve`）。
 *
 * 关于多实现时的选择：
 *   消费方（DispatchServiceImpl）按 Spring 的 @Order 排好序取第一个。
 *   注意「没标 @Order 的 bean」在 OrderComparator 里不是 0，而是与 LOWEST_PRECEDENCE 同值，
 *   排序会退化成 bean 注册顺序 —— 所以**新增实现请显式标 @Order**，不要依赖默认值。
 *   实例模块的实现已标 HIGHEST_PRECEDENCE，稳定排在前面。
 */
public interface HaEndpointResolver {

    /**
     * 解析实例连接信息
     *
     * @param instanceId 实例编号
     * @return 连接信息，不会为 null；实例不存在 / 未配令牌时抛业务异常
     */
    HaEndpoint resolve(Long instanceId);

}
