/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.edu.enrollment;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.edu.enrollment.vo.EduEnrollmentPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.edu.enrollment.vo.EduEnrollmentSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.edu.EduEnrollmentDO;
import cn.iocoder.yudao.module.saas.dal.mysql.edu.EduEnrollmentMapper;
import cn.iocoder.yudao.module.saas.service.edu.clazz.EduClassService;
import cn.iocoder.yudao.module.saas.service.edu.student.EduStudentService;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;

/**
 * 教育 - 报名 Service 实现
 */
@Service
@Validated
public class EduEnrollmentServiceImpl implements EduEnrollmentService {

    private static final ErrorCode ENROLLMENT_NOT_EXISTS = new ErrorCode(1_003_004_001, "报名记录不存在");
    private static final ErrorCode ENROLLMENT_DUPLICATE = new ErrorCode(1_003_004_002, "该学员已报名这个班级");
    private static final ErrorCode ENROLLMENT_STATUS_ILLEGAL = new ErrorCode(1_003_004_003, "当前报名状态不允许该操作");

    private static final int STATUS_PENDING = 0;
    private static final int STATUS_APPROVED = 1;
    private static final int STATUS_REJECTED = 2;
    private static final int STATUS_CANCELLED = 3;

    /** 缴费状态：0 未付 1 部分 2 已付 3 已退 */
    private static final int PAY_UNPAID = 0;
    private static final int PAY_PARTIAL = 1;
    private static final int PAY_PAID = 2;
    private static final int PAY_REFUNDED = 3;

    @Resource
    private EduEnrollmentMapper enrollmentMapper;
    @Resource
    private EduStudentService studentService;
    @Resource
    private EduClassService classService;

    @Override
    public Long createEnrollment(EduEnrollmentSaveReqVO reqVO) {
        // 关联完整性：学员和班级都必须真实存在，否则会留下指向空气的报名记录
        studentService.getStudent(reqVO.getStudentId());
        classService.getClass(reqVO.getClassId());

        EduEnrollmentDO exists = enrollmentMapper.selectByStudentAndClass(
                reqVO.getStudentId(), reqVO.getClassId());
        if (exists != null) {
            // 被驳回 / 已取消的旧记录可以重新报名：
            // 表上有 (tenant_id, student_id, class_id) 的唯一索引且不区分状态，
            // 直接插新行会撞索引，所以复用这条记录、重置为待审。
            boolean retryable = exists.getStatus() != null
                    && (exists.getStatus() == STATUS_REJECTED || exists.getStatus() == STATUS_CANCELLED);
            if (!retryable) {
                throw exception(ENROLLMENT_DUPLICATE);
            }
            EduEnrollmentDO reuse = new EduEnrollmentDO();
            reuse.setId(exists.getId());
            reuse.setStatus(STATUS_PENDING);
            reuse.setEnrollTime(LocalDateTime.now());
            reuse.setFee(reqVO.getFee());
            reuse.setRemark(reqVO.getRemark());
            BigDecimal paid = reqVO.getPaidAmount() == null ? BigDecimal.ZERO : reqVO.getPaidAmount();
            reuse.setPaidAmount(paid);
            reuse.setPayStatus(derivePayStatus(reqVO.getFee(), paid));
            enrollmentMapper.updateById(reuse);
            return exists.getId();
        }

        EduEnrollmentDO enrollment = BeanUtils.toBean(reqVO, EduEnrollmentDO.class);
        enrollment.setId(null);
        enrollment.setStatus(STATUS_PENDING);
        if (enrollment.getEnrollTime() == null) {
            enrollment.setEnrollTime(LocalDateTime.now());
        }
        if (enrollment.getPaidAmount() == null) {
            enrollment.setPaidAmount(BigDecimal.ZERO);
        }
        // 前端只填「已缴金额」，缴费状态由后端按 fee/paidAmount 推导。
        // 原来直接取 VO 的 payStatus（表单默认 0），填了钱也永远显示「未付」。
        enrollment.setPayStatus(derivePayStatus(enrollment.getFee(), enrollment.getPaidAmount()));
        try {
            enrollmentMapper.insert(enrollment);
        } catch (DuplicateKeyException e) {
            // 并发首次报名：两个请求都查不到旧记录，同时 insert 撞 uk_edu_enrollment。
            // 这里不在事务里（方法未加 @Transactional），可以安全转成业务提示。
            throw exception(ENROLLMENT_DUPLICATE);
        }
        return enrollment.getId();
    }

    @Override
    public void updateEnrollment(EduEnrollmentSaveReqVO reqVO) {
        EduEnrollmentDO exists = validateExists(reqVO.getId());
        // 状态只能通过 approve / reject / cancel 变更，编辑表单不许直接改
        EduEnrollmentDO updateObj = BeanUtils.toBean(reqVO, EduEnrollmentDO.class);
        updateObj.setStatus(null);
        // 缴费状态同样由金额推导；已退款的记录不被编辑覆盖，退款状态只能走退款流程改回
        if (exists.getPayStatus() == null || exists.getPayStatus() != PAY_REFUNDED) {
            BigDecimal fee = reqVO.getFee() != null ? reqVO.getFee() : exists.getFee();
            BigDecimal paid = reqVO.getPaidAmount() != null ? reqVO.getPaidAmount() : exists.getPaidAmount();
            updateObj.setPayStatus(derivePayStatus(fee, paid));
        } else {
            updateObj.setPayStatus(null);
        }
        enrollmentMapper.updateById(updateObj);
    }

    @Override
    public void deleteEnrollment(Long id) {
        EduEnrollmentDO enrollment = validateExists(id);
        // 已通过的要先把名额还回去，再删
        if (enrollment.getStatus() != null && enrollment.getStatus() == STATUS_APPROVED) {
            classService.decreaseEnrolled(enrollment.getClassId());
        }
        enrollmentMapper.deleteById(id);
    }

    @Override
    public EduEnrollmentDO getEnrollment(Long id) {
        return validateExists(id);
    }

    @Override
    public PageResult<EduEnrollmentDO> getEnrollmentPage(EduEnrollmentPageReqVO reqVO) {
        return enrollmentMapper.selectPage(reqVO);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void approve(Long id) {
        EduEnrollmentDO enrollment = validateExists(id);
        // 用条件更新「抢占」这条报名：只有仍是待审时才改得动。
        // 两个管理员同时点「通过」时，后到的那次 update 影响 0 行、直接报状态非法，
        // 不会出现「先各自读到待审、再各占一次名额」导致班级超卖。
        int rows = enrollmentMapper.update(null, new LambdaUpdateWrapper<EduEnrollmentDO>()
                .set(EduEnrollmentDO::getStatus, STATUS_APPROVED)
                .eq(EduEnrollmentDO::getId, id)
                .eq(EduEnrollmentDO::getStatus, STATUS_PENDING));
        if (rows == 0) {
            throw exception(ENROLLMENT_STATUS_ILLEGAL);
        }
        // 抢到之后才占名额；名额已满会抛异常，整笔事务回滚，状态退回待审
        classService.increaseEnrolled(enrollment.getClassId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reject(Long id) {
        validateExists(id);
        int rows = enrollmentMapper.update(null, new LambdaUpdateWrapper<EduEnrollmentDO>()
                .set(EduEnrollmentDO::getStatus, STATUS_REJECTED)
                .eq(EduEnrollmentDO::getId, id)
                .eq(EduEnrollmentDO::getStatus, STATUS_PENDING));
        if (rows == 0) {
            throw exception(ENROLLMENT_STATUS_ILLEGAL);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancel(Long id) {
        // 加行锁读：不加锁时「读到的状态」可能当场就被并发的审核改掉，
        // 拿它判断要不要退名额会漏减（班级 enrolled 永久 +1）
        EduEnrollmentDO enrollment = id == null ? null
                : enrollmentMapper.selectOne(new LambdaQueryWrapperX<EduEnrollmentDO>()
                        .eq(EduEnrollmentDO::getId, id)
                        .last("FOR UPDATE"));
        if (enrollment == null) {
            throw exception(ENROLLMENT_NOT_EXISTS);
        }
        // 条件更新抢占：只有「待审 / 已通过」才取消得了，重复点「取消」影响 0 行直接报错
        int rows = enrollmentMapper.update(null, new LambdaUpdateWrapper<EduEnrollmentDO>()
                .set(EduEnrollmentDO::getStatus, STATUS_CANCELLED)
                .eq(EduEnrollmentDO::getId, id)
                .in(EduEnrollmentDO::getStatus, STATUS_PENDING, STATUS_APPROVED));
        if (rows == 0) {
            throw exception(ENROLLMENT_STATUS_ILLEGAL);
        }
        // 只有原本「已通过」才占过名额，才需要退回
        if (enrollment.getStatus() != null && enrollment.getStatus() == STATUS_APPROVED) {
            classService.decreaseEnrolled(enrollment.getClassId());
        }
    }

    private EduEnrollmentDO validateExists(Long id) {
        if (id == null) {
            throw exception(ENROLLMENT_NOT_EXISTS);
        }
        EduEnrollmentDO enrollment = enrollmentMapper.selectById(id);
        if (enrollment == null) {
            throw exception(ENROLLMENT_NOT_EXISTS);
        }
        return enrollment;
    }

    /**
     * 按已缴金额与应缴金额推导缴费状态。
     *
     * <ul>
     *   <li>已缴 &lt;= 0：未付</li>
     *   <li>0 &lt; 已缴 &lt; 应缴：部分</li>
     *   <li>已缴 &gt;= 应缴（应缴 &gt; 0）：已付</li>
     *   <li>应缴未填或为 0：只要缴了钱就算已付，避免「0 元班」永远显示未付</li>
     * </ul>
     */
    static int derivePayStatus(BigDecimal fee, BigDecimal paidAmount) {
        if (paidAmount == null || paidAmount.compareTo(BigDecimal.ZERO) <= 0) {
            return PAY_UNPAID;
        }
        if (fee == null || fee.compareTo(BigDecimal.ZERO) <= 0) {
            return PAY_PAID;
        }
        return paidAmount.compareTo(fee) >= 0 ? PAY_PAID : PAY_PARTIAL;
    }
}
