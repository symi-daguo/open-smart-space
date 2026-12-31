/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.customer;

import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerImportExecuteRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerImportPrecheckRespVO;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

/**
 * 客户批量导入
 *
 * 三步走，和产品导入同一套交互：
 *   1. 下载模板（CSV 表头）；
 *   2. 预检：只解析不写库，返回总行数 / 可导入 / 重复 / 错误明细（带行号）；
 *   3. 执行：分批落库，部分成功也保存，失败明细带行号。
 *
 * 不提供「覆盖已有客户」：客户是业务主数据，按手机号命中就更新会把门店、归属人、
 * 客户池状态一起改掉，风险远大于收益。重复的行一律计入失败明细，让客户自己决定删哪条。
 */
public interface CustomerImportService {

    /** 输出导入模板（CSV，UTF-8 带 BOM，否则 Excel 双击打开中文全乱码） */
    void writeTemplate(HttpServletResponse response) throws IOException;

    /** 预检：解析 + 校验，不写库 */
    CustomerImportPrecheckRespVO precheck(MultipartFile file);

    /** 执行导入：每 500 行一批独立事务，部分成功即保存 */
    CustomerImportExecuteRespVO execute(MultipartFile file);
}
