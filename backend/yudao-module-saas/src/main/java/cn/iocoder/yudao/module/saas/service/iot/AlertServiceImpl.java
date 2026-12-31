/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.AlertEventPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.AlertRulePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.AlertRuleSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.AlertEventDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.AlertRuleDO;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.AlertEventMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.AlertRuleMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.DeviceMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.HaInstanceMapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import static cn.iocoder.yudao.module.saas.iot.IotErrorCode.ALERT_RULE_NAME_DUPLICATE;
import static cn.iocoder.yudao.module.saas.iot.IotErrorCode.ALERT_RULE_NOT_EXISTS;
import static cn.iocoder.yudao.module.saas.iot.IotErrorCode.ALERT_RULE_TARGET_REQUIRED;
import static cn.iocoder.yudao.module.saas.iot.IotErrorCode.ALERT_RULE_THRESHOLD_REQUIRED;
import static cn.iocoder.yudao.module.saas.iot.IotErrorCode.ALERT_RULE_TYPE_INVALID;

/**
 * 设备告警 Service 实现（配置与查询）
 *
 * 检测那部分在 {@link AlertEvaluator}：它按实例拉 states、判阈值、去重、发通知，
 * 和这里的增删改查是两件完全不同的事，放在一个类里只会互相干扰。
 *
 * 规则与事件的定位差别：
 *   规则是可改可删的配置（继承 TenantBaseDO，有 update_time / deleted）；
 *   事件是只增不改的日志（只有 create_time）。所以这里只给规则 CRUD，
 *   事件只有分页查询 —— 没有「修改事件」「删除事件」的接口。
 */
@Service
@Validated
@Slf4j
public class AlertServiceImpl implements AlertService {

    private static final int LEVEL_DEFAULT = 2;
    /** 通知渠道：群机器人 Webhook */
    private static final int CHANNEL_WECOM = 1;
    private static final Set<String> OPERATORS = Set.of("gt", "gte", "lt", "lte", "eq");

    @Resource
    private AlertRuleMapper alertRuleMapper;
    @Resource
    private AlertEventMapper alertEventMapper;
    @Resource
    private AlertEvaluator alertEvaluator;
    @Resource
    private AlertNotifier alertNotifier;
    @Resource
    private HaInstanceMapper haInstanceMapper;
    @Resource
    private DeviceMapper deviceMapper;

    // ==================== 规则 CRUD ====================

    @Override
    public Long createRule(AlertRuleSaveReqVO createReqVO) {
        validateRule(createReqVO);
        String name = createReqVO.getName().trim();
        if (alertRuleMapper.selectByName(name, null) != null) {
            throw exception(ALERT_RULE_NAME_DUPLICATE, name);
        }
        AlertRuleDO rule = new AlertRuleDO();
        rule.setName(name);
        rule.setType(createReqVO.getType());
        rule.setTargetId(createReqVO.getTargetId());
        rule.setOperator(createReqVO.getOperator());
        rule.setThreshold(createReqVO.getThreshold());
        rule.setLevel(createReqVO.getLevel() == null ? LEVEL_DEFAULT : createReqVO.getLevel());
        // 新建默认启用：配了规则却忘了开，是「告警不响」最常见的原因
        rule.setEnabled(createReqVO.getEnabled() == null || createReqVO.getEnabled());
        rule.setNotifyChannel(createReqVO.getNotifyChannel() == null ? CHANNEL_WECOM : createReqVO.getNotifyChannel());
        rule.setRemark(createReqVO.getRemark());
        alertRuleMapper.insert(rule);
        return rule.getId();
    }

    @Override
    public void updateRule(AlertRuleSaveReqVO updateReqVO) {
        AlertRuleDO old = getRule(updateReqVO.getId());
        validateRule(updateReqVO);
        String name = updateReqVO.getName().trim();
        if (alertRuleMapper.selectByName(name, old.getId()) != null) {
            throw exception(ALERT_RULE_NAME_DUPLICATE, name);
        }
        // 用 wrapper 逐列 set 而不是 updateById：
        // 「把 threshold 清空」「把 targetId 改成全部」都是把列置 NULL，
        // 而 updateById 会跳过 null 字段，这些操作会静默失效。
        // 传一个空实体（不是 null）是为了让 MetaObjectHandler 补上 update_time。
        alertRuleMapper.update(new AlertRuleDO(), new LambdaUpdateWrapper<AlertRuleDO>()
                .eq(AlertRuleDO::getId, old.getId())
                .set(AlertRuleDO::getName, name)
                .set(AlertRuleDO::getType, updateReqVO.getType())
                .set(AlertRuleDO::getTargetId, updateReqVO.getTargetId())
                .set(AlertRuleDO::getOperator, updateReqVO.getOperator())
                .set(AlertRuleDO::getThreshold, updateReqVO.getThreshold())
                .set(AlertRuleDO::getLevel, updateReqVO.getLevel() == null ? LEVEL_DEFAULT : updateReqVO.getLevel())
                .set(AlertRuleDO::getEnabled, updateReqVO.getEnabled() == null || updateReqVO.getEnabled())
                .set(AlertRuleDO::getNotifyChannel,
                        updateReqVO.getNotifyChannel() == null ? CHANNEL_WECOM : updateReqVO.getNotifyChannel())
                .set(AlertRuleDO::getRemark, updateReqVO.getRemark()));
    }

    @Override
    public void deleteRule(Long id) {
        getRule(id);
        // 逻辑删除：已产生的事件里冗余了规则名，规则删掉之后历史仍然能读懂
        alertRuleMapper.deleteById(id);
    }

    @Override
    public AlertRuleDO getRule(Long id) {
        AlertRuleDO rule = id == null ? null : alertRuleMapper.selectById(id);
        if (rule == null) {
            throw exception(ALERT_RULE_NOT_EXISTS);
        }
        return rule;
    }

    @Override
    public PageResult<AlertRuleDO> getRulePage(AlertRulePageReqVO pageReqVO) {
        return alertRuleMapper.selectPage(pageReqVO);
    }

    // ==================== 事件 ====================

    @Override
    public PageResult<AlertEventDO> getEventPage(AlertEventPageReqVO pageReqVO) {
        return alertEventMapper.selectPage(pageReqVO);
    }

    // ==================== 检测 ====================

    @Override
    public void evaluate() {
        alertEvaluator.evaluate();
    }

    @Override
    public AlertNotifier.NotifyResult sendTestNotify() {
        return alertNotifier.sendText("【智能空间平台 IoT 告警】这是一条测试通知，收到说明 webhook 配置正确。"
                + "时间：" + LocalDateTime.now());
    }

    // ==================== 校验 ====================

    /**
     * 跨字段校验（注解做不到的部分）
     *
     * type=3（数值阈值）不允许多目标：给「全部设备」配一条数值阈值，
     * 会把所有 switch 的 on/off、sensor 的电量按同一个阈值判一遍，产生的告警 99% 是噪声。
     * 要监控某个设备的数值，就指定那台设备。
     */
    private void validateRule(AlertRuleSaveReqVO reqVO) {
        Integer type = reqVO.getType();
        if (type == null || (type != AlertRuleDO.TYPE_INSTANCE_OFFLINE
                && type != AlertRuleDO.TYPE_DEVICE_OFFLINE
                && type != AlertRuleDO.TYPE_DEVICE_THRESHOLD)) {
            throw exception(ALERT_RULE_TYPE_INVALID);
        }
        if (reqVO.getNotifyChannel() != null && reqVO.getNotifyChannel() != CHANNEL_WECOM) {
            throw invalidParamException("通知渠道目前只支持 1（群机器人 Webhook）");
        }
        // 监控对象必须真实存在：指向一个已删除的实例/设备时，规则会永远不触发却看不出来
        if (reqVO.getTargetId() != null) {
            boolean exists = type == AlertRuleDO.TYPE_INSTANCE_OFFLINE
                    ? haInstanceMapper.selectById(reqVO.getTargetId()) != null
                    : deviceMapper.selectById(reqVO.getTargetId()) != null;
            if (!exists) {
                throw invalidParamException("监控对象不存在（编号 " + reqVO.getTargetId() + "），请重新选择");
            }
        }
        if (type != AlertRuleDO.TYPE_DEVICE_THRESHOLD) {
            return;
        }
        if (reqVO.getTargetId() == null) {
            throw exception(ALERT_RULE_TARGET_REQUIRED, reqVO.getName());
        }
        if (!StringUtils.hasText(reqVO.getOperator()) || !OPERATORS.contains(reqVO.getOperator())
                || reqVO.getThreshold() == null) {
            throw exception(ALERT_RULE_THRESHOLD_REQUIRED);
        }
    }

}
