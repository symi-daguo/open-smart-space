/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.contract;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.saas.framework.mybatis.JsonbTypeHandler;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 合同模板 DO
 *
 * autoResultMap = true 是必须的：没有它，@TableField(typeHandler = JsonbTypeHandler.class)
 * 只在写入时生效，查询回来 jsonb 列会被当成普通字符串塞给 String 字段 —— 这里恰好
 * 字段类型就是 String，看着「没坏」，但一旦换成本地类型或 MyBatis 版本升级就会静默失败。
 * 本项目所有带 jsonb 列的 DO 一律加 autoResultMap。
 */
@TableName(value = "ele_contract_template", autoResultMap = true)
@Data
@EqualsAndHashCode(callSuper = true)
public class EleContractTemplateDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private String name;

    /** 模板编号 MB + yyyyMMddHHmmss + 3 位随机；真正兜底是 uk_ele_template_no */
    private String templateNo;

    /** 模板 PDF 的文件地址（infra 文件存储返回的 URL） */
    private String pdfUrl;

    /** 页数，上传 PDF 时用 PDFBox 解析后落库，前端标注器据此决定有几步 */
    private Integer pageCount;

    /**
     * 字段定义数组，JSON 字符串（jsonb 列）
     *
     * 字段名带 Json 后缀而不是叫 fields：VO 里 fields 是 List<ContractFieldDef>，
     * 同名会让 BeanUtils 在 DO ↔ VO 拷贝时尝试「字符串转集合」，转换结果不可控。
     * 不同名之后，转换统一走 Service 里的显式编解码（与 ProjectAcceptanceDO.photosJson 同一套）。
     */
    @TableField(value = "fields", typeHandler = JsonbTypeHandler.class)
    private String fieldsJson;

    /** 每页标注底图 {"1":"url"}，JSON 字符串（jsonb 列）；只给人拖框看，不参与 PDF 渲染 */
    @TableField(value = "base_images", typeHandler = JsonbTypeHandler.class)
    private String baseImagesJson;

    private String description;

    /** 1 启用 0 停用 */
    private Integer enabled;

}
