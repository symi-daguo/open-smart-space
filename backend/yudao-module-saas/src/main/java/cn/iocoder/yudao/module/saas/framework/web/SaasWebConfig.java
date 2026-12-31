/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.framework.web;

import jakarta.annotation.Resource;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * saas 模块的 Web 配置
 *
 * 目前只挂一个拦截器：批量删除闸门。放在这里而不是塞进某个业务模块，
 * 是因为它管的是「所有 delete-list」，不属于任何单一业务。
 */
@Configuration
public class SaasWebConfig implements WebMvcConfigurer {

    @Resource
    private BatchDeleteGuard batchDeleteGuard;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(batchDeleteGuard).addPathPatterns("/**");
    }
}
