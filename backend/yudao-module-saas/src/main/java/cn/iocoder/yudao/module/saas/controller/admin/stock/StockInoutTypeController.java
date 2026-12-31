/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.stock;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockInoutTypePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockInoutTypeSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockInoutTypeDO;
import cn.iocoder.yudao.module.saas.service.stock.StockInoutTypeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 出入库类型字典 Controller
 *
 * 权限点独立（saas:stock:inouttype:*）而不是复用库存的：
 * 维护字典是「改规则」，入出库是「动货」，两者不该是同一个角色。
 *
 * 【当前状态：接口可用，单据表单未接通，菜单已隐藏（P2 二期再做）】
 * stock_flow.biz_type 目前只可能出现 IN / OUT / TRANSFER / PICKOUT 四个编码，
 * 因为每个编码对应一个独立的后端动作，语义并不通用：
 *   - TRANSFER 一次要写一进一出两条流水，还要校验 toWarehouseId；
 *   - PICKOUT 必须带 projectId，bizNo 固定记 PRJ-{projectId}；
 *   - 销售出货 / 项目出货（ShipForm → StockSaleServiceImpl / StockProjectOutServiceImpl）
 *     直接调 stockOut，bizType 写死 OUT，表单上根本没有类型下拉。
 * 所以「只把前端下拉换成字典列表」等于选得中但存不进：自定义 code 提交后要么落到
 * 前端的 switch default（弹成功但什么都没发生），要么被后端改成 OUT/IN。
 *
 * 二期要真正接通，下面四件事必须一起做，缺一件就是假接通：
 *   1) StockChangeReqVO 增加 bizType，stockIn/stockOut 按字典校验 code + direction 再落流水；
 *   2) StockTypeSelect 放开四码过滤，自定义码按 direction 路由到入库 / 出库端点；
 *   3) 销售出货 / 项目出货链路透传选中的类型（不再写死 BIZ_TYPE_OUT）；
 *   4) 流水页的 bizTypeLabel 改成按字典翻译，否则自定义码只能显示英文 code。
 * 在接通之前，system_menu 900623 用 visible=FALSE 隐藏（不是 deleted：历史授权与
 * 流水筛选还引用这批 id），表结构、种子数据与接口全部保留，改完把 visible 改回 TRUE 即可。
 */
@Tag(name = "管理后台 - 出入库类型")
@RestController
@RequestMapping("/saas/stock/in-out-type")
@Validated
public class StockInoutTypeController {

    @Resource
    private StockInoutTypeService stockInoutTypeService;

    @GetMapping("/page")
    @Operation(summary = "获得出入库类型分页")
    @PreAuthorize("@ss.hasPermission('saas:stock:inouttype:query')")
    public CommonResult<PageResult<StockInoutTypeDO>> getTypePage(@Valid StockInoutTypePageReqVO pageReqVO) {
        return success(stockInoutTypeService.getTypePage(pageReqVO));
    }

    @GetMapping("/list-all-simple")
    @Operation(summary = "获得出入库类型精简列表", description = "只返回启用项，供单据表单的类型下拉使用；字典为空时返回内置四种")
    @PreAuthorize("@ss.hasPermission('saas:stock:inouttype:query')")
    public CommonResult<List<StockInoutTypeDO>> getTypeSimpleList() {
        return success(stockInoutTypeService.getSimpleList());
    }

    @PostMapping("/create")
    @Operation(summary = "新增出入库类型", description = "新增项一律非内置，可删除（未被流水引用时）")
    @PreAuthorize("@ss.hasPermission('saas:stock:inouttype:create')")
    public CommonResult<Long> createType(@Valid @RequestBody StockInoutTypeSaveReqVO createReqVO) {
        return success(stockInoutTypeService.createType(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "修改出入库类型", description = "内置项的编码不允许修改（历史流水按编码归类）")
    @PreAuthorize("@ss.hasPermission('saas:stock:inouttype:update')")
    public CommonResult<Boolean> updateType(@Valid @RequestBody StockInoutTypeSaveReqVO updateReqVO) {
        stockInoutTypeService.updateType(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除出入库类型", description = "内置项与已被流水引用的项会被拒绝，请改用停用")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:stock:inouttype:delete')")
    public CommonResult<Boolean> deleteType(@RequestParam("id") Long id) {
        stockInoutTypeService.deleteType(id);
        return success(true);
    }

    @PutMapping("/update-status")
    @Operation(summary = "启用 / 停用出入库类型", description = "内置项只能停用不能删除，就是这个入口")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:stock:inouttype:update')")
    public CommonResult<Boolean> updateTypeStatus(@RequestParam("id") Long id,
                                                  @RequestParam("status") Integer status) {
        stockInoutTypeService.updateStatus(id, status);
        return success(true);
    }

}
