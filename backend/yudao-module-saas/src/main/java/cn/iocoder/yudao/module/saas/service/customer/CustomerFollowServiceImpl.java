/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.customer;

import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.follow.CustomerFollowSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.follow.CustomerLoseReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.follow.CustomerLostReasonStatVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerFollowRecordDO;
import cn.iocoder.yudao.module.saas.dal.mysql.customer.CustomerFollowRecordMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.customer.CustomerMapper;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.CUSTOMER_LOST_REASON_EMPTY;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.CUSTOMER_NO_PERMISSION;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.CUSTOMER_NOT_EXISTS;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.FOLLOW_RECORD_NOT_EXISTS;

/**
 * 客户跟进记录 / 丢单原因 Service 实现
 */
@Slf4j
@Service
@Validated
public class CustomerFollowServiceImpl implements CustomerFollowService {

    /** 跟进方式兜底：前端不传时按电话处理 */
    private static final String FOLLOW_TYPE_DEFAULT = "phone";
    /** 超期客户列表默认条数 */
    private static final int OVERDUE_DEFAULT_LIMIT = 20;
    /** 超期客户列表条数上限，避免前端传超大值一次拉全表 */
    private static final int OVERDUE_MAX_LIMIT = 100;

    @Resource
    private CustomerMapper customerMapper;
    @Resource
    private CustomerFollowRecordMapper followRecordMapper;

    @Override
    public List<CustomerFollowRecordDO> listByCustomerId(Long customerId) {
        CustomerDO customer = validateCustomer(customerId);
        return followRecordMapper.selectListByCustomerId(customer.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createFollow(CustomerFollowSaveReqVO reqVO) {
        CustomerDO customer = validateCustomer(reqVO.getCustomerId());

        CustomerFollowRecordDO record = new CustomerFollowRecordDO();
        record.setCustomerId(customer.getId());
        record.setReceptionId(reqVO.getReceptionId());
        record.setFollowType(reqVO.getFollowType() == null || reqVO.getFollowType().isBlank()
                ? FOLLOW_TYPE_DEFAULT : reqVO.getFollowType().trim());
        record.setContent(reqVO.getContent());
        record.setNextFollowTime(reqVO.getNextFollowTime());
        // 跟进人默认当前登录人；内部调用 / 定时任务取不到登录人时留空
        record.setOwnerId(SecurityFrameworkUtils.getLoginUserId());
        // 归属门店跟客户主表走：跟进记录本身不单独选门店，数据范围收束用客户 dept_id
        record.setDeptId(customer.getDeptId());
        followRecordMapper.insert(record);

        // 回填客户主表：最近跟进时间置为当前；下次跟进时间只在本次有计划时覆盖，
        // 没填就保留客户原来的计划时间，不能把已有的下次跟进清空。
        LambdaUpdateWrapper<CustomerDO> update = new LambdaUpdateWrapper<CustomerDO>()
                .eq(CustomerDO::getId, customer.getId())
                .set(CustomerDO::getLastFollowTime, LocalDateTime.now())
                .set(CustomerDO::getUpdateTime, LocalDateTime.now());
        if (reqVO.getNextFollowTime() != null) {
            update.set(CustomerDO::getNextFollowTime, reqVO.getNextFollowTime());
        }
        customerMapper.update(null, update);
        return record.getId();
    }

    @Override
    public void deleteFollow(Long id) {
        CustomerFollowRecordDO record = id == null ? null : followRecordMapper.selectById(id);
        if (record == null) {
            throw exception(FOLLOW_RECORD_NOT_EXISTS);
        }
        // 归属校验跟客户主表走：跟进记录不另设门店，越权判断落到它所属客户上
        validateCustomer(record.getCustomerId());
        followRecordMapper.deleteById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void loseCustomer(CustomerLoseReqVO reqVO) {
        CustomerDO customer = validateCustomer(reqVO.getId());
        String reason = reqVO.getLostReason();
        if (reason == null || reason.isBlank()) {
            throw exception(CUSTOMER_LOST_REASON_EMPTY);
        }
        customerMapper.update(null, new LambdaUpdateWrapper<CustomerDO>()
                .eq(CustomerDO::getId, customer.getId())
                .set(CustomerDO::getStatus, 4)
                .set(CustomerDO::getLostReason, reason.trim())
                .set(CustomerDO::getLostNote, reqVO.getLostNote())
                .set(CustomerDO::getLostTime, LocalDateTime.now())
                .set(CustomerDO::getUpdateTime, LocalDateTime.now()));
    }

    @Override
    public List<CustomerLostReasonStatVO> statLostReasons() {
        List<Map<String, Object>> rows = customerMapper.selectLostReasonStat();
        List<CustomerLostReasonStatVO> result = new ArrayList<>(rows.size());
        for (Map<String, Object> row : rows) {
            String reason = str(row, "reason");
            result.add(new CustomerLostReasonStatVO(reason == null || reason.isBlank() ? "other" : reason,
                    toLong(row.get("count"))));
        }
        return result;
    }

    @Override
    public List<CustomerDO> listOverdue(Integer limit) {
        int size = limit == null || limit <= 0 ? OVERDUE_DEFAULT_LIMIT : Math.min(limit, OVERDUE_MAX_LIMIT);
        return customerMapper.selectOverdueFollowList(LocalDateTime.now(), size);
    }

    /**
     * 校验客户存在且在当前账号数据范围内
     *
     * 与 CustomerServiceImpl.getCustomer 同一口径：跨门店 / 空部门走业务错误码，
     * 不裸抛 500。
     */
    private CustomerDO validateCustomer(Long id) {
        CustomerDO customer = id == null ? null : customerMapper.selectById(id);
        if (customer == null) {
            throw exception(CUSTOMER_NOT_EXISTS);
        }
        try {
            DeptScopeUtils.assertSameDept(customer.getDeptId());
        } catch (IllegalArgumentException e) {
            // 复用客户域的越权错误码，前端拿到「无权操作其他门店的客户」
            throw exception(CUSTOMER_NO_PERMISSION);
        }
        return customer;
    }

    private static Long toLong(Object value) {
        if (value == null) {
            return 0L;
        }
        if (value instanceof Number number) {
            return number.longValue();
        }
        return Long.parseLong(String.valueOf(value));
    }

    private static String str(Map<String, Object> row, String key) {
        Object v = row.get(key);
        if (v == null) {
            v = row.get(key.toUpperCase());
        }
        return v == null ? null : String.valueOf(v);
    }
}
