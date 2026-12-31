/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.wanshifu;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectDispatchDO;
import cn.iocoder.yudao.module.saas.dal.mysql.project.ProjectDispatchMapper;
import cn.iocoder.yudao.module.saas.framework.wanshifu.config.WanshifuProperties;
import cn.iocoder.yudao.module.saas.framework.wanshifu.core.WanshifuClient;
import cn.iocoder.yudao.module.saas.framework.wanshifu.core.bo.WanshifuOrderCreateBO;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 把派工单派到万师傅平台。
 *
 * <p><b>为什么单独一个 Service 而不是塞进 ProjectDispatchServiceImpl</b>：
 * 派工单本身有完整生命周期（建单→派工→开工→完工→结算→作废），
 * 第三方对接只是其中一个可选动作。混进主 Service 会让它同时承担
 * "内部派工"和"外部对接"两件事，改任一方都容易碰到另一方的逻辑。
 *
 * <p><b>下单是异步的</b>：接口返回成功只代表万师傅"接收了"，不代表"下单成功"。
 * 所以这里的做法是：提交成功后把状态标成"提交中"，等回调回来才确定。
 * 千万别在这里直接把 localStatus 推成"已派单"——师傅还没影呢。
 */
@Slf4j
@Service
public class WanshifuDispatchService {
    /*
     * 注意：本类的校验一律抛 invalidParamException（ServiceException，400 类），
     * 不要抛 IllegalArgumentException / IllegalStateException。
     * 全局异常处理器只认 ServiceException，其它 RuntimeException 会被包成
     * code=500「系统异常」，前端拿不到具体原因（0.3.123 修过这个）。
     */


    /** 提交后的中间状态（回调确认前用它占位） */
    public static final String THIRD_STATUS_SUBMITTING = "submitting";

    @Resource
    private ProjectDispatchMapper projectDispatchMapper;
    @Resource
    private WanshifuClient wanshifuClient;
    @Resource
    private WanshifuProperties wanshifuProperties;

    /**
     * 把派工单提交到万师傅。
     *
     * @param dispatchId 派工单 id
     * @return 万师傅原始响应
     * @throws cn.iocoder.yudao.framework.common.exception.ServiceException
     *         派工单不存在 / 信息不完整 / 重复提交 / 对接未配置。
     *         这里必须抛 ServiceException（走 invalidParamException），不能抛
     *         IllegalArgumentException —— 后者不被全局异常处理器识别，
     *         会被当成 500 系统异常返回，前端只看到「系统异常」看不到原因。
     */
    public JsonNode submitOrder(Long dispatchId) {
        ProjectDispatchDO dispatch = projectDispatchMapper.selectById(dispatchId);
        if (dispatch == null) {
            throw invalidParamException("派工单不存在：" + dispatchId);
        }
        if (!wanshifuProperties.isReady()) {
            throw invalidParamException("万师傅对接未配置，请先在配置里填 license-id / company-secret");
        }
        // 重复提交保护：已经提交过（有 third_order_no 或处于提交中）就不再发
        if (THIRD_STATUS_SUBMITTING.equals(dispatch.getThirdStatus())) {
            throw invalidParamException("该派工单已提交过，正在等待万师傅确认，不要重复提交");
        }
        if (dispatch.getThirdOrderNo() != null && !dispatch.getThirdOrderNo().isBlank()) {
            throw invalidParamException("该派工单已关联万师傅订单：" + dispatch.getThirdOrderNo());
        }

        validateRequiredFields(dispatch);
        WanshifuOrderCreateBO bo = buildOrder(dispatch);

        JsonNode resp;
        try {
            resp = wanshifuClient.createOrder(List.of(bo));
        } catch (WanshifuClient.WanshifuException e) {
            // 网络/HTTP 层失败：记下原因，让前端能看到为什么派不出去
            saveError(dispatch, "调用下单接口失败：" + e.getMessage());
            throw e;
        }

        if (!WanshifuClient.isSuccess(resp)) {
            String msg = resp == null ? "无响应" : String.valueOf(resp.get("retMsg"));
            saveError(dispatch, "万师傅拒绝：" + msg);
            throw invalidParamException("万师傅拒绝下单：" + msg);
        }

        // 只有"接收成功"，等回调才能确认下单结果
        ProjectDispatchDO update = new ProjectDispatchDO();
        update.setId(dispatch.getId());
        update.setSource(2);                                  // 2=万师傅
        update.setThirdStatus(THIRD_STATUS_SUBMITTING);       // 提交中，回调确认后改
        update.setThirdErrorMsg(null);
        update.setThirdSyncTime(LocalDateTime.now());
        projectDispatchMapper.updateById(update);
        log.info("[wanshifu] 派工单 {} 已提交下单，等待回调确认", dispatch.getDispatchNo());
        return resp;
    }

    /**
     * 批量提交派单到万师傅。
     *
     * <p><b>为什么逐条提交而不是拼成一个 List 发过去</b>：
     * 万师傅的下单接口虽然支持批量，但**结果仍然是异步回调**，
     * 而且一条失败会整批返回失败原因，分不清是哪条。
     * 逐条提交能让每条都有自己的成败和错误原因，前端能精确显示"第 3 条地址不全"。
     *
     * <p><b>为什么单条失败不中断整批</b>：客户的真实场景是"这 10 套里先装 8 套"，
     * 因为一条数据不全就让整批失败，等于逼用户逐条去试。
     *
     * @param dispatchIds 派工单 id 列表
     * @return 每条的结果：key=派工单 id，value=成功/失败原因
     */
    public Map<Long, String> submitBatch(List<Long> dispatchIds) {
        if (dispatchIds == null || dispatchIds.isEmpty()) {
            throw invalidParamException("请先选择要提交的派工单");
        }
        if (dispatchIds.size() > 50) {
            throw invalidParamException("一次最多提交 50 条，避免长时间占用请求");
        }
        Map<Long, String> result = new LinkedHashMap<>();
        for (Long id : dispatchIds) {
            try {
                submitOrder(id);
                result.put(id, "已提交");
            } catch (Exception e) {
                // 单条失败记下来继续下一条
                result.put(id, "失败：" + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
            }
        }
        return result;
    }

    /**
     * 关闭万师傅订单。
     *
     * @param dispatchId 派工单 id
     * @param reason     关单原因
     */
    public JsonNode cancelOrder(Long dispatchId, String reason) {
        ProjectDispatchDO dispatch = projectDispatchMapper.selectById(dispatchId);
        if (dispatch == null) {
            throw invalidParamException("派工单不存在：" + dispatchId);
        }
        if (dispatch.getThirdOrderNo() == null || dispatch.getThirdOrderNo().isBlank()) {
            throw invalidParamException("该派工单还没关联万师傅订单，无法关单");
        }
        if (!wanshifuProperties.isReady()) {
            throw invalidParamException("万师傅对接未配置");
        }
        // 关单接口用 thirdOrderNo（我方单号）
        JsonNode resp = wanshifuClient.closeOrder(dispatch.getDispatchNo(), reason);
        if (!WanshifuClient.isSuccess(resp)) {
            String msg = resp == null ? "无响应" : String.valueOf(resp.get("retMsg"));
            saveError(dispatch, "关单被拒：" + msg);
            throw invalidParamException("关单失败：" + msg);
        }
        log.info("[wanshifu] 派工单 {} 关单已提交", dispatch.getDispatchNo());
        return resp;
    }

    // ==================== 内部 ====================

    /**
     * 校验下单必填项。缺一个都别发——发出去被对方驳回，排查成本比自己拦住高得多。
     */
    private void validateRequiredFields(ProjectDispatchDO d) {
        StringBuilder missing = new StringBuilder();
        if (isBlank(d.getBuyerName())) missing.append("客户姓名、");
        if (isBlank(d.getBuyerPhone())) missing.append("客户手机、");
        if (isBlank(d.getServiceProvince())) missing.append("省、");
        if (isBlank(d.getServiceCity())) missing.append("市、");
        if (isBlank(d.getServiceCounty())) missing.append("区/县、");
        if (isBlank(d.getServiceAddress())) missing.append("详细地址、");
        if (d.getThirdServeCategory() == null) missing.append("服务类目、");
        if (d.getThirdServeType() == null) missing.append("服务类型、");
        if (missing.length() > 0) {
            String fields = missing.substring(0, missing.length() - 1);
            saveError(d, "下单信息不完整，缺少：" + fields);
            throw invalidParamException("下单信息不完整，缺少：" + fields);
        }
        // 手机号格式：万师傅要求 ^1[3456789][0-9]{9}$
        if (!d.getBuyerPhone().matches("^1[3456789][0-9]{9}$")) {
            saveError(d, "客户手机号格式不正确：" + d.getBuyerPhone());
            throw invalidParamException("客户手机号格式不正确：" + d.getBuyerPhone());
        }
    }

    private WanshifuOrderCreateBO buildOrder(ProjectDispatchDO d) {
        WanshifuOrderCreateBO bo = new WanshifuOrderCreateBO();
        bo.setOrderId(d.getDispatchNo());          // 用派工单号当第三方订单号，唯一且可回溯
        bo.setServeCategory(d.getThirdServeCategory());
        bo.setServeType(d.getThirdServeType());
        bo.setBuyerName(d.getBuyerName());
        bo.setBuyerPhone(d.getBuyerPhone());
        bo.setProvince(d.getServiceProvince());
        bo.setCity(d.getServiceCity());
        bo.setCounty(d.getServiceCounty());
        bo.setAddress(d.getServiceAddress());
        // 商家联系人：暂时用派工单上的工人信息不合适（工人还没定），
        // 这里留空会触发对方校验，所以用客户信息占位并在注释里标明待补
        bo.setContactName(d.getBuyerName());
        bo.setContactPhone(d.getBuyerPhone());
        bo.setBuyerNote(String.join(" / ", filterBlank(d.getStageName(), d.getRemark())));

        WanshifuOrderCreateBO.Goods goods = new WanshifuOrderCreateBO.Goods();
        goods.setGoodsNumber(1);
        // 派工单没有商品明细时，用施工阶段名占位（报价招标模式不强制 goodsName）
        goods.setGoodsName(isBlank(d.getStageName()) ? "现场服务" : d.getStageName());
        bo.setGoodsList(List.of(goods));
        return bo;
    }

    private void saveError(ProjectDispatchDO d, String msg) {
        ProjectDispatchDO update = new ProjectDispatchDO();
        update.setId(d.getId());
        update.setThirdErrorMsg(msg.length() > 500 ? msg.substring(0, 500) : msg);
        update.setThirdSyncTime(LocalDateTime.now());
        try {
            projectDispatchMapper.updateById(update);
        } catch (Exception e) {
            log.warn("[wanshifu] 记录失败原因时出错，dispatchId={}", d.getId(), e);
        }
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private static String[] filterBlank(String... vals) {
        return java.util.Arrays.stream(vals).filter(v -> v != null && !v.isBlank()).toArray(String[]::new);
    }
}
