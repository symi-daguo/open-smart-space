/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.linkage;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.saas.controller.admin.system.vo.LinkageRuleRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.system.vo.LinkageRuleUpdateReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.aftersale.AftersaleTypeDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.system.LinkageRuleDO;
import cn.iocoder.yudao.module.saas.dal.mysql.aftersale.AftersaleTypeMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.system.LinkageRuleMapper;
import cn.iocoder.yudao.module.saas.framework.module.ModuleRegistry;
import cn.iocoder.yudao.module.saas.service.system.ModuleService;
import tools.jackson.core.type.TypeReference;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

/**
 * 板块联动规则配置实现
 */
@Service
@Slf4j
public class LinkageRuleServiceImpl implements LinkageRuleService {

    @Resource
    private LinkageRuleMapper ruleMapper;
    @Resource
    private AftersaleTypeMapper aftersaleTypeMapper;
    @Resource
    private ModuleService moduleService;

    @Override
    public List<LinkageRuleRespVO> getRuleList() {
        Map<String, LinkageRuleDO> rowMap = new HashMap<>();
        for (LinkageRuleDO row : ruleMapper.selectList()) {
            rowMap.put(row.getRuleCode(), row);
        }
        List<LinkageRuleRespVO> result = new ArrayList<>(LinkageRuleRegistry.ALL.size());
        for (LinkageRuleRegistry.RuleDef def : LinkageRuleRegistry.ALL) {
            LinkageRuleDO row = rowMap.get(def.code());
            LinkageRuleRespVO vo = new LinkageRuleRespVO();
            vo.setCode(def.code());
            vo.setName(def.name());
            vo.setDescription(def.description());
            vo.setTriggerDesc(def.triggerDesc());
            vo.setEnabled(row != null && Boolean.TRUE.equals(row.getEnabled()));
            Long typeId = row == null ? null : parseTypeId(row.getConfigJson());
            vo.setTypeId(typeId);
            if (typeId != null) {
                AftersaleTypeDO type = aftersaleTypeMapper.selectById(typeId);
                vo.setTypeName(type == null ? null : type.getName());
            }
            vo.setTriggerCount(row == null || row.getTriggerCount() == null ? 0 : row.getTriggerCount());
            vo.setLastTriggerTime(row == null ? null : row.getLastTriggerTime());
            vo.setLastTriggerResult(row == null ? null : row.getLastTriggerResult());
            vo.setLastTriggerRef(row == null ? null : row.getLastTriggerRef());

            List<String> names = new ArrayList<>();
            List<String> disabledNames = new ArrayList<>();
            for (String dep : def.dependsOn()) {
                String name = ModuleRegistry.nameOf(dep);
                names.add(name);
                if (!moduleService.isEnabled(dep)) {
                    disabledNames.add(name);
                }
            }
            vo.setDependsOnNames(names);
            vo.setDisabledDependNames(disabledNames);
            result.add(vo);
        }
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateRule(LinkageRuleUpdateReqVO reqVO) {
        LinkageRuleRegistry.RuleDef def = LinkageRuleRegistry.get(reqVO.getCode());
        if (def == null) {
            throw invalidParamException("未知的联动规则：" + reqVO.getCode());
        }
        boolean enabled = Boolean.TRUE.equals(reqVO.getEnabled());
        Long typeId = reqVO.getTypeId();
        if (enabled) {
            if (typeId == null) {
                throw invalidParamException("启用联动规则前，必须先选择自动建单使用的售后类型");
            }
            AftersaleTypeDO type = aftersaleTypeMapper.selectById(typeId);
            if (type == null) {
                throw invalidParamException("选择的售后类型不存在，请重新选择");
            }
            if (Integer.valueOf(1).equals(type.getStatus())) {
                throw invalidParamException("售后类型「" + type.getName() + "」已停用，请先启用或换一个类型");
            }
            List<String> disabled = new ArrayList<>();
            for (String dep : def.dependsOn()) {
                if (!moduleService.isEnabled(dep)) {
                    disabled.add(ModuleRegistry.nameOf(dep));
                }
            }
            if (!disabled.isEmpty()) {
                throw invalidParamException("依赖板块「" + String.join("、", disabled)
                        + "」已关闭，请先在板块管理中开启后再启用本条联动");
            }
        }

        String configJson = typeId == null ? null : "{\"typeId\":" + typeId + "}";
        LinkageRuleDO existing = ruleMapper.selectByRuleCode(reqVO.getCode());
        if (existing == null) {
            LinkageRuleDO row = new LinkageRuleDO();
            row.setRuleCode(reqVO.getCode());
            row.setEnabled(enabled);
            row.setConfigJson(configJson);
            row.setTriggerCount(0);
            ruleMapper.insert(row);
            return;
        }
        // 只更新开关与配置：触发统计由 recordTrigger 单独维护，保存开关不能把它们冲掉
        LinkageRuleDO update = new LinkageRuleDO();
        update.setId(existing.getId());
        update.setEnabled(enabled);
        update.setConfigJson(configJson);
        ruleMapper.updateById(update);
    }

    @Override
    public boolean isEnabled(String ruleCode) {
        LinkageRuleRegistry.RuleDef def = LinkageRuleRegistry.get(ruleCode);
        if (def == null) {
            return false;
        }
        // 依赖板块被关闭时视作未启用：不能在板块已关闭的情况下还在后台往它的表里写数据
        for (String dep : def.dependsOn()) {
            if (!moduleService.isEnabled(dep)) {
                return false;
            }
        }
        LinkageRuleDO row = ruleMapper.selectByRuleCode(ruleCode);
        return row != null && Boolean.TRUE.equals(row.getEnabled());
    }

    @Override
    public Long getTypeId(String ruleCode) {
        LinkageRuleDO row = ruleMapper.selectByRuleCode(ruleCode);
        return row == null ? null : parseTypeId(row.getConfigJson());
    }

    @Override
    public void recordTrigger(String ruleCode, String result, String ref, boolean success) {
        LinkageRuleDO row = ruleMapper.selectByRuleCode(ruleCode);
        if (row == null) {
            return;
        }
        LinkageRuleDO update = new LinkageRuleDO();
        update.setId(row.getId());
        update.setLastTriggerTime(LocalDateTime.now());
        update.setLastTriggerResult(clip(result, 250));
        update.setLastTriggerRef(clip(ref, 60));
        int count = row.getTriggerCount() == null ? 0 : row.getTriggerCount();
        update.setTriggerCount(success ? count + 1 : count);
        ruleMapper.updateById(update);
    }

    // ==================== 私有 ====================

    /** 用 Jackson 读 configJson 里的 typeId，不手写字符串切割（字段顺序变了就解析错） */
    private Long parseTypeId(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            Map<String, Object> map = JsonUtils.parseObject(json, new TypeReference<Map<String, Object>>() {
            });
            if (map == null) {
                return null;
            }
            Object value = map.get("typeId");
            if (value instanceof Number number) {
                return number.longValue();
            }
            if (value instanceof String text && !text.isBlank()) {
                return Long.parseLong(text.trim());
            }
        } catch (Exception e) {
            log.warn("[parseTypeId][configJson 不是合法 JSON，忽略] json={}", json);
        }
        return null;
    }

    private static String clip(String text, int maxLength) {
        if (text == null) {
            return null;
        }
        return text.length() <= maxLength ? text : text.substring(0, maxLength);
    }
}