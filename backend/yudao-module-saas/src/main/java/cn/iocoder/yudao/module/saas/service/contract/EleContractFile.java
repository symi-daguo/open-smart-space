/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.contract;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 下载用的文件载体
 *
 * 为什么先在内存里拼好再写 response：一旦 response 开始输出字节，
 * 后面再抛业务异常就只能给用户一个下载了一半的残文件（PDF 打不开）。
 * 见 PlanExportController 的同类说明。
 */
@Data
@AllArgsConstructor
public class EleContractFile {

    private byte[] content;

    /** 下载显示的文件名，如 HT202610290001.pdf */
    private String fileName;

}
