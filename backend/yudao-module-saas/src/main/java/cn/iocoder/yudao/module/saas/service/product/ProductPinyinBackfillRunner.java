/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.product;

import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * 启动时回填历史产品拼音（仅处理 pinyin / pinyin_abbr 为空的行，幂等）
 */
@Component
@Slf4j
public class ProductPinyinBackfillRunner implements ApplicationRunner {

    @Resource
    private ProductCatalogService productCatalogService;

    @Override
    public void run(ApplicationArguments args) {
        try {
            productCatalogService.backfillPinyin();
        } catch (Throwable ex) {
            log.warn("[ProductPinyinBackfillRunner] backfill skipped: {}", ex.getMessage());
        }
    }
}