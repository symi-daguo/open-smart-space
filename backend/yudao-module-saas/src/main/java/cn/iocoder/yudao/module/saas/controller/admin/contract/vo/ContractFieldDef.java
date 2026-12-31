/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.contract.vo;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 模板字段定义（模板 fields(jsonb) 数组的元素）
 *
 * <h3>坐标两套口径，必须说清楚，否则字会写到框外面</h3>
 * <ul>
 *   <li>{@code coordMode = "absolute"}（默认）：x / y / width / height 是 <b>PDF 点</b>，
 *       原点在 <b>左下角</b>、Y 向上。这是 PDF 自己的坐标系。</li>
 *   <li>{@code coordMode = "percent"}：x / width 是相对 <b>页宽</b> 的百分比，
 *       y / height 相对 <b>页高</b>，原点在 <b>左上角</b>、Y 向下。
 *       前端拖拽标注器用的就是这一套（标注底图是 &lt;img&gt;，显示尺寸随布局变，
 *       而 PDF 页面尺寸前端拿不到，存绝对点必错）。</li>
 * </ul>
 *
 * 屏幕坐标（左上角原点）→ PDF 坐标（左下角原点）的换算，两种模式各自是：
 * <pre>
 * absolute:  pdfX = x                     pdfY = y                      （前端已经算好）
 * percent :  pdfX = x / 100 * pageWidth    pdfY = pageHeight - y / 100 * pageHeight
 *                                                - height / 100 * pageHeight
 * </pre>
 * 关键在最后那个减 height：屏幕上 y 是框的<b>上边缘</b>，PDF 要的是框的<b>下边缘</b>，
 * 少减一个框高，整块内容就会上移一格，正好压到表格线上。
 *
 * <p>{@code @JsonAlias} 是为了同时吃两套字段名：前端标注器里叫 {@code pageNo / w / h}，
 * 接口文档里叫 {@code page / width / height}。别名只影响反序列化，输出永远是后者。
 */
@Data
public class ContractFieldDef {

    @Schema(description = "字段标识（英文/下划线），渲染时按它从 fieldValues 里取值", example = "partyA")
    private String key;

    @Schema(description = "显示名，合同表单里给用户看的标签", example = "甲方")
    private String label;

    @Schema(description = "字段类型：text 文本 / date 日期 / amount 金额（金额右对齐 + 千分位）",
            example = "text")
    private String type;

    @Schema(description = "页码，从 1 开始", example = "1")
    @JsonAlias({"pageNo"})
    private Integer page;

    @Schema(description = "坐标口径：absolute（默认，PDF 点、左下原点）/ percent（百分比、左上原点）",
            example = "absolute")
    private String coordMode;

    @Schema(description = "X：absolute 时是 PDF 点，percent 时是页宽百分比")
    private Double x;

    @Schema(description = "Y：absolute 时是 PDF 点（左下原点），percent 时是页高百分比（左上原点）")
    private Double y;

    @Schema(description = "宽：absolute 时是 PDF 点，percent 时是页宽百分比")
    @JsonAlias({"w"})
    private Double width;

    @Schema(description = "高：absolute 时是 PDF 点，percent 时是页高百分比")
    @JsonAlias({"h"})
    private Double height;

    @Schema(description = "字号（PDF 点），不传按 10；超长文字会自动缩小到 5 为止，再缩就截断")
    private Double fontSize;

    /** 仅供引擎判断口径；@JsonIgnore 避免它变成一个多余的输出字段 percentMode */
    @JsonIgnore
    public boolean isPercentMode() {
        return "percent".equalsIgnoreCase(coordMode);
    }

}
