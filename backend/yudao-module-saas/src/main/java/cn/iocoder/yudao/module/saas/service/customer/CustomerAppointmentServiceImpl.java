/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.customer;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerAppointmentPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerAppointmentSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerAppointmentStatusReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerAppointmentDO;
import cn.iocoder.yudao.module.saas.dal.mysql.customer.CustomerAppointmentMapper;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.CustomerExtraErrorCode.*;

/**
 * 门店预约 Service 实现
 *
 * <h3>时段冲突的判定窗口</h3>
 * 同门店 + 预约时间落在 [t-30min, t+30min) + 状态属于「占用中」→ 冲突。
 * 30 分钟是一个「到店接待 + 简单讲解」的最小单元：把它设成 0（只挡同一秒）
 * 等于没做冲突检测，设成 2 小时又会把不同客户正常错峰的需求挡掉。
 * 窗口长度是常量 {@link #SLOT_MINUTES}，要调就调这一个地方。
 *
 * 为什么不建库级排他约束：PG 要表达「区间不重叠 + 只对某几个状态生效」
 * 需要 btree_gist 扩展 + tsrange + 带 WHERE 的 EXCLUDE，成本远高于收益
 * （这张表读多写少，并发建单只发生在前台两个人同时操作时）。
 * 理论上并发下可能漏判一条，接受这个风险并在表注释里写明。
 */
@Service
@Validated
@Slf4j
public class CustomerAppointmentServiceImpl implements CustomerAppointmentService {

    /** 待确认 */
    public static final int STATUS_PENDING = 1;
    /** 已确认 */
    public static final int STATUS_CONFIRMED = 2;
    /** 已到店 */
    public static final int STATUS_ARRIVED = 3;
    /** 已取消 */
    public static final int STATUS_CANCELLED = 4;
    /** 爽约 */
    public static final int STATUS_NO_SHOW = 5;

    /** 冲突窗口（分钟）：前后各 30 分钟 */
    private static final int SLOT_MINUTES = 30;

    /** 中国大陆手机号；与 CustomerServiceImpl.PHONE_PATTERN 同一口径 */
    private static final Pattern PHONE_PATTERN = Pattern.compile("^1[3-9]\\d{9}$");
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("MM-dd HH:mm");

    /** 状态 → 文案（错误提示里要用中文，不能把 1/2/3 直接甩给用户） */
    private static final Map<Integer, String> STATUS_LABELS = Map.of(
            STATUS_PENDING, "待确认",
            STATUS_CONFIRMED, "已确认",
            STATUS_ARRIVED, "已到店",
            STATUS_CANCELLED, "已取消",
            STATUS_NO_SHOW, "爽约"
    );

    /**
     * 允许的流转：1 → 2/4，2 → 3/4/5
     *
     * 3/4/5 是终态，不做「改回待确认」：已到店的记录被改回待确认，
     * 到店率统计会当场变小，而统计是老板看渠道/门店表现的唯一依据。
     */
    private static final Map<Integer, Set<Integer>> ALLOWED_TRANSITIONS = Map.of(
            STATUS_PENDING, Set.of(STATUS_CONFIRMED, STATUS_CANCELLED),
            STATUS_CONFIRMED, Set.of(STATUS_ARRIVED, STATUS_CANCELLED, STATUS_NO_SHOW)
    );

    @Resource
    private CustomerAppointmentMapper customerAppointmentMapper;

    @Override
    public PageResult<CustomerAppointmentDO> getAppointmentPage(CustomerAppointmentPageReqVO reqVO) {
        // 前端不传 deptId 不等于「不限门店」，收束到当前登录人的门店子树。
        // 不收束的话示例门店甲前台能看到示例门店乙全部客户的手机号（同 CustomerServiceImpl 的口径）。
        reqVO.setDeptId(DeptScopeUtils.resolveScopeDeptId(reqVO.getDeptId()));
        return customerAppointmentMapper.selectPage(reqVO);
    }

    @Override
    public CustomerAppointmentDO getAppointment(Long id) {
        return validateAppointmentExists(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createAppointment(CustomerAppointmentSaveReqVO reqVO) {
        validateBasic(reqVO);
        LocalDateTime appointTime = reqVO.getAppointTime();
        if (appointTime.isBefore(LocalDate.now().atStartOfDay())) {
            // 不允许往过去建单：日历上「上个月的预约」会成为一笔查不到来源的脏数据，
            // 而真正需要补录的场景应该走客户档案而不是预约排期
            throw exception(APPOINTMENT_TIME_REQUIRED);
        }

        Long deptId = resolveDeptId(reqVO.getDeptId());
        // 门店与部门当前是一回事，store_id 不传就落 dept_id，
        // 保证「按门店筛选」永远有值可筛（否则新建的预约在门店筛选里全都消失）
        Long storeId = reqVO.getStoreId() != null ? reqVO.getStoreId() : deptId;
        validateNoConflict(storeId, appointTime, null);

        CustomerAppointmentDO appointment = new CustomerAppointmentDO();
        appointment.setDeptId(deptId);
        appointment.setStoreId(storeId);
        appointment.setCustomerId(reqVO.getCustomerId());
        appointment.setCustomerName(reqVO.getCustomerName().trim());
        appointment.setPhone(normalizePhone(reqVO.getPhone()));
        appointment.setAppointTime(appointTime);
        appointment.setRemark(reqVO.getRemark());
        appointment.setStatus(STATUS_PENDING);
        customerAppointmentMapper.insert(appointment);
        return appointment.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateAppointment(CustomerAppointmentSaveReqVO reqVO) {
        CustomerAppointmentDO existing = validateAppointmentExists(reqVO.getId());
        assertAppointmentDept(existing.getDeptId());
        // 已到店 / 已取消 / 爽约的预约不允许再改内容：改了就说明「到店记录」可以被事后
        // 改成别的时间，到店率统计失去意义。要改请先走状态回退（产品上暂不支持）。
        if (!Objects.equals(existing.getStatus(), STATUS_PENDING)
                && !Objects.equals(existing.getStatus(), STATUS_CONFIRMED)) {
            throw exception(APPOINTMENT_UPDATE_FORBIDDEN, statusLabel(existing.getStatus()));
        }
        validateBasic(reqVO);

        Long storeId = reqVO.getStoreId() != null ? reqVO.getStoreId() : existing.getStoreId();
        // 排除自己：只改备注、时间不变时不该跟自己冲突
        validateNoConflict(storeId, reqVO.getAppointTime(), reqVO.getId());

        CustomerAppointmentDO updateObj = new CustomerAppointmentDO();
        updateObj.setId(reqVO.getId());
        updateObj.setStoreId(storeId);
        updateObj.setCustomerId(reqVO.getCustomerId());
        updateObj.setCustomerName(reqVO.getCustomerName().trim());
        updateObj.setPhone(normalizePhone(reqVO.getPhone()));
        updateObj.setAppointTime(reqVO.getAppointTime());
        updateObj.setRemark(reqVO.getRemark());
        // 不在这里改 status / deptId：状态走 updateAppointmentStatus，
        // 部门是数据权限锚点，改动它会让这条预约从某些人的列表里消失
        customerAppointmentMapper.updateById(updateObj);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateAppointmentStatus(CustomerAppointmentStatusReqVO reqVO) {
        Integer target = reqVO.getStatus();
        Integer expect = reqVO.getExpectStatus();
        if (!STATUS_LABELS.containsKey(target)) {
            throw exception(APPOINTMENT_STATUS_INVALID, String.valueOf(target));
        }
        CustomerAppointmentDO existing = validateAppointmentExists(reqVO.getId());
        assertAppointmentDept(existing.getDeptId());

        // 用「前端看到的那个状态」做流转校验，而不是库里当前的状态：
        // 用户点的是他在界面上看到的按钮，判断也必须基于同一份快照，
        // 否则提示会出现「你看到的是待确认，但系统说不能从已到店取消」这种自相矛盾的文案。
        Set<Integer> allowed = ALLOWED_TRANSITIONS.getOrDefault(expect, Set.of());
        if (!allowed.contains(target)) {
            throw exception(APPOINTMENT_STATUS_FORBIDDEN,
                    statusLabel(expect), actionLabel(target));
        }

        int rows = customerAppointmentMapper.updateStatusIfMatch(reqVO.getId(), expect, target);
        if (rows == 0) {
            // 条件更新没抢到：说明别人刚改过。重读一次，把用户真正能看到的状态写进错误里，
            // 而不是线程栈里那个已经过期的 expectStatus
            CustomerAppointmentDO latest = customerAppointmentMapper.selectById(reqVO.getId());
            throw exception(APPOINTMENT_STATUS_CHANGED,
                    latest == null ? "记录已被删除" : statusLabel(latest.getStatus()));
        }
        log.info("[updateAppointmentStatus][预约 {} {} -> {}]", reqVO.getId(), expect, target);
    }

    @Override
    public void deleteAppointment(Long id) {
        CustomerAppointmentDO existing = validateAppointmentExists(id);
        // 删除比修改更危险：改错了还能改回来，删错了记录就没了
        assertAppointmentDept(existing.getDeptId());
        customerAppointmentMapper.deleteById(id);
    }

    // ==================== 私有方法 ====================

    private CustomerAppointmentDO validateAppointmentExists(Long id) {
        CustomerAppointmentDO appointment = id == null ? null : customerAppointmentMapper.selectById(id);
        if (appointment == null) {
            throw exception(APPOINTMENT_NOT_EXISTS);
        }
        // v1.1.2：直读预约同样过部门归属校验（原先只有写/改/删入口拦截，按 id 直读可越权）。
        // 写路径随后还会再调一次 assertAppointmentDept，重复校验不改变语义。
        assertAppointmentDept(appointment.getDeptId());
        return appointment;
    }

    /** 姓名必填 + 手机号若填了必须合法（空手机号允许：散客可能只留称呼） */
    private void validateBasic(CustomerAppointmentSaveReqVO reqVO) {
        if (reqVO.getCustomerName() == null || reqVO.getCustomerName().isBlank()) {
            throw exception(APPOINTMENT_CUSTOMER_NAME_REQUIRED);
        }
        if (reqVO.getAppointTime() == null) {
            throw exception(APPOINTMENT_TIME_REQUIRED);
        }
        String phone = reqVO.getPhone();
        if (phone != null && !phone.isBlank() && !PHONE_PATTERN.matcher(phone.trim()).matches()) {
            throw exception(APPOINTMENT_PHONE_INVALID);
        }
    }

    /** 空手机号落 null：'' 会占着一个「值」，后续按手机号查客户时匹配出一堆空串 */
    private String normalizePhone(String phone) {
        return phone == null || phone.isBlank() ? null : phone.trim();
    }

    /**
     * 部门兜底
     *
     * 落 0 而不是报错：与 DeptScopeUtils 对「未挂部门账号」的处理保持一致
     * （写入落 0，查询按 dept 0 收束），这样刚建完的预约自己立刻看得见。
     */
    private Long resolveDeptId(Long requestDeptId) {
        if (requestDeptId != null) {
            return requestDeptId;
        }
        Long ownDeptId = SecurityFrameworkUtils.getLoginUserDeptId();
        if (ownDeptId == null) {
            log.warn("[resolveDeptId][用户 {} 未挂部门，预约落 dept=0]",
                    SecurityFrameworkUtils.getLoginUserId());
            return 0L;
        }
        return ownDeptId;
    }

    private void assertAppointmentDept(Long dataDeptId) {
        try {
            DeptScopeUtils.assertSameDept(dataDeptId);
        } catch (IllegalArgumentException e) {
            // DeptScopeUtils 抛的是通用参数异常，转成客户域自己的错误码，
            // 前端才能提示「无权操作其他门店的预约」而不是一句泛化参数错误
            throw exception(APPOINTMENT_NO_PERMISSION);
        }
    }

    /**
     * 时段冲突检测
     *
     * @param excludeId 修改时排除自己
     */
    private void validateNoConflict(Long storeId, LocalDateTime appointTime, Long excludeId) {
        if (storeId == null || appointTime == null) {
            return;
        }
        LocalDateTime begin = appointTime.minusMinutes(SLOT_MINUTES);
        LocalDateTime end = appointTime.plusMinutes(SLOT_MINUTES);
        CustomerAppointmentDO conflict =
                customerAppointmentMapper.selectConflictOne(storeId, begin, end, excludeId);
        if (conflict == null) {
            return;
        }
        throw exception(APPOINTMENT_TIME_CONFLICT,
                appointTime.format(TIME_FMT),
                SLOT_MINUTES,
                conflict.getAppointTime() == null ? "-" : conflict.getAppointTime().format(TIME_FMT),
                conflict.getCustomerName() == null ? "" : conflict.getCustomerName());
    }

    private static String statusLabel(Integer status) {
        if (status == null) {
            return "未知";
        }
        return STATUS_LABELS.getOrDefault(status, String.valueOf(status));
    }

    /** 流转动作的中文名，用在「当前状态为 X，不能 Y」的提示里 */
    private static String actionLabel(Integer target) {
        if (target == null) {
            return "执行该操作";
        }
        switch (target) {
            case STATUS_CONFIRMED:
                return "确认";
            case STATUS_ARRIVED:
                return "标记到店";
            case STATUS_CANCELLED:
                return "取消";
            case STATUS_NO_SHOW:
                return "标记爽约";
            default:
                return "执行该操作";
        }
    }
}
