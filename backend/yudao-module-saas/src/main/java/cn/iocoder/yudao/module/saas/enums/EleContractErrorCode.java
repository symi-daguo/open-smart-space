/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.enums;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;

/**
 * 电子合同错误码（号段 1_110_012_xxx）
 *
 * 号段来源：写入前 grep 过全仓库（java + sql + ts），1_110_001 ~ 1_110_011 已占用
 * （客户导入 / 客户字段 / 库存盘点 / 项目三单据 / 采购 / 库存 / 库存单据 /
 *   出入库类型 / 客户扩展 / 组织架构 / 产品图 …），1_110_012 为空。
 *
 * 子段划分（同一文件内分段，避免并行开发时互相改同一行）：
 *   0xx 电子印章 / 1xx 合同模板 / 2xx 合同实例与签署 / 3xx PDF 引擎
 *
 * 单独成接口而不是塞进 ErrorCodeConstants：那个文件是并行开发都会改的公共文件，
 * 放进去必然冲突（与 ProjectDocErrorCode、OrgTreeErrorCode 同一套理由）。
 */
public interface EleContractErrorCode {

    // ==================== 电子印章 1_110_012_0xx ====================

    ErrorCode SEAL_NOT_EXISTS = new ErrorCode(1_110_012_000, "印章不存在或已被删除，请刷新后重试");

    ErrorCode SEAL_IMAGE_REQUIRED = new ErrorCode(1_110_012_001,
            "请先上传印章图片。没有图片的印章盖到合同上是一片空白，等同于没盖章");

    ErrorCode SEAL_TYPE_INVALID = new ErrorCode(1_110_012_002,
            "印章类型只能是 1 企业公章 / 2 合同章 / 3 个人签名章");

    /** 印章图上传后拿不到像素宽高时，盖章框只能按正方形硬拉，圆章会变椭圆 */
    ErrorCode SEAL_IMAGE_INVALID = new ErrorCode(1_110_012_003,
            "印章图片无法识别（需为 PNG/JPG 且能读出像素宽高）");

    ErrorCode SEAL_OPACITY_INVALID = new ErrorCode(1_110_012_004,
            "不透明度必须在 10 ~ 100 之间。低于 10 的印章在打印件上几乎看不见");

    ErrorCode SEAL_DISABLED = new ErrorCode(1_110_012_005,
            "印章「{}」已停用，不能用于签署");

    /** 两个人同时点「设为默认」：唯一索引 uk_ele_seal_default 会挡掉一个，转成人话 */
    ErrorCode SEAL_DEFAULT_CONFLICT = new ErrorCode(1_110_012_006,
            "设置默认印章冲突（同时有人在改默认章），请刷新后重试");

    // ==================== 合同模板 1_110_012_1xx ====================

    ErrorCode TEMPLATE_NOT_EXISTS = new ErrorCode(1_110_012_100, "合同模板不存在或已被删除");

    ErrorCode TEMPLATE_DISABLED = new ErrorCode(1_110_012_101,
            "模板「{}」已停用，不能用于新建合同");

    ErrorCode TEMPLATE_PDF_REQUIRED = new ErrorCode(1_110_012_102,
            "请先上传模板 PDF。模板的字段坐标是相对页面的，没有 PDF 就没有页宽页高");

    /** 上传的东西不是 PDF / 加密 / 损坏：PDFBox 解析会在 3 个不同位置抛 3 种异常，统一到这里 */
    ErrorCode TEMPLATE_PDF_INVALID = new ErrorCode(1_110_012_103,
            "PDF 解析失败：文件可能不是 PDF、已加密或已损坏");

    ErrorCode TEMPLATE_PDF_EMPTY = new ErrorCode(1_110_012_104,
            "该 PDF 没有任何页面，无法作为合同模板");

    ErrorCode TEMPLATE_FIELD_INVALID = new ErrorCode(1_110_012_105,
            "第 {} 个字段定义不合法（缺少 key，或坐标/页码超出页面范围）");

    // ==================== 合同实例 / 签署 1_110_012_2xx ====================

    ErrorCode CONTRACT_NOT_EXISTS = new ErrorCode(1_110_012_200, "合同不存在或已被删除");

    /**
     * 状态不允许：{}1 = 当前状态文案，{}2 = 想做的动作
     * 写成「当前状态 + 该做什么」而不是「禁止操作」：合同是给客户看的，
     * 报「当前状态为已签署，不能重复签署」才能直接告诉业务下一步该走作废还是重开。
     */
    ErrorCode CONTRACT_STATUS_FORBIDDEN = new ErrorCode(1_110_012_201,
            "合同当前状态为「{}」，不能{}。请刷新后确认合同状态");

    ErrorCode CONTRACT_NO_CONFLICT = new ErrorCode(1_110_012_202,
            "合同编号生成冲突（同时有人在建合同），请稍后重试");

    /** 签署前置：没有先 generate-pdf 就没有 pdf_url，签出来的章无处可盖 */
    ErrorCode CONTRACT_PDF_NOT_GENERATED = new ErrorCode(1_110_012_203,
            "合同尚未生成 PDF，不能签署。请先点「生成 PDF」并确认内容无误");

    /**
     * 条件更新影响 0 行 = 别人已经签完了。
     * 单列一个错误码而不是复用 CONTRACT_STATUS_FORBIDDEN：并发抢签要给「已有人先签」的明确提示，
     * 否则用户会以为是系统抽风而反复点，第二次点击又落在同一个分支上。
     */
    ErrorCode CONTRACT_SIGN_CONFLICT = new ErrorCode(1_110_012_204,
            "该合同已被其他人签署（或状态已变更），本次签署未生效，请刷新后查看");

    ErrorCode CONTRACT_VERIFY_PARAM_REQUIRED = new ErrorCode(1_110_012_205,
            "请提供合同编号或文件哈希（contentHash）用于验真");

    ErrorCode CONTRACT_DEPT_FORBIDDEN = new ErrorCode(1_110_012_206,
            "无权操作其他门店的合同");

    ErrorCode CONTRACT_FILE_MISSING = new ErrorCode(1_110_012_207,
            "合同文件不存在或已被清理（{}）。可重新生成 PDF，但已签署的合同只能作废重签");

    ErrorCode CONTRACT_FIELD_REQUIRED = new ErrorCode(1_110_012_208,
            "缺少必填字段「{}」的值，生成的合同会留白");

    ErrorCode CONTRACT_SIGN_PAGE_INVALID = new ErrorCode(1_110_012_209,
            "签署页码 {} 超出 PDF 范围（共 {} 页）");

    ErrorCode CONTRACT_SIGN_AREA_INVALID = new ErrorCode(1_110_012_210,
            "盖章区域必须落在页面内（宽高需大于 0，且不超出页面边界）");

    /**
     * 待签 PDF 的字节与库里记录的 content_hash 对不上。
     *
     * <p>之前只在生成/签署时写 hash，签署前从不校验 —— 文件被替换（或存储层被覆盖）后
     * 照样能签，签出来的合同与存证 hash 永久不一致，事后无法自证没被改过。
     */
    ErrorCode CONTRACT_FILE_TAMPERED = new ErrorCode(1_110_012_211,
            "待签合同文件与存证哈希不一致，疑似被替换，已阻断签署");

    // ==================== PDF 引擎 1_110_012_3xx ====================

    /** 字体文件缺失：classpath 里的 NotoSansSC-Regular.otf 被打包漏了，中文会全变方块 */
    ErrorCode PDF_FONT_MISSING = new ErrorCode(1_110_012_300,
            "中文字体加载失败（fonts/NotoSansSC-Regular.otf），请联系运维检查部署包");

    ErrorCode PDF_RENDER_FAILED = new ErrorCode(1_110_012_301,
            "PDF 生成失败：{}");

    ErrorCode PDF_TEMPLATE_BROKEN = new ErrorCode(1_110_012_302,
            "模板 PDF 无法打开（可能已加密或损坏），请重新上传模板");

}
