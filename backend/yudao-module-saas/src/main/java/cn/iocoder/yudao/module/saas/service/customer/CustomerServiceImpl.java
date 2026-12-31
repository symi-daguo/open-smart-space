/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.customer;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerBatchResultVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerPoolPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerPoolStatVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerTransferReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerTransferResultVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.aftersale.AftersaleDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.contract.EleContractDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.finance.VoucherDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectDO;
import cn.iocoder.yudao.module.saas.dal.mysql.contract.EleContractMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.customer.CustomerMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.finance.VoucherMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.project.ProjectMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.project.ProjectTaskMapper;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.locks.ReentrantLock;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.*;

/**
 * 客户 Service 实现
 */
@Service
@Validated
@Slf4j
public class CustomerServiceImpl implements CustomerService {

    /** 中国大陆手机号 */
    private static final Pattern PHONE_PATTERN = Pattern.compile("^1[3-9]\\d{9}$");
    private static final DateTimeFormatter NO_DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");

    /** 客户编号前缀：KH + yyyyMMdd + 4 位当日序号 */
    private static final String CUSTOMER_NO_PREFIX = "KH";
    /** 当日序号上限（4 位） */
    private static final int CUSTOMER_NO_MAX_SEQ = 9999;
    /** 编号撞唯一索引后的最大尝试次数（首次 + 重试 2 次） */
    private static final int CUSTOMER_NO_MAX_ATTEMPTS = 3;
    /** 手机号唯一索引名，用来从 DuplicateKeyException 里区分「撞的是手机号还是编号」 */
    private static final String CUSTOMER_PHONE_UK_NAME = "uk_crm_customer_phone";

    /**
     * 客户编号分配的进程内互斥
     *
     * 唯一索引 + 重试能保证「不重号」，但只能容错、不能避免：并发撞号后失败方
     * 要白等一次退避，极端情况下 3 次都没抢到就直接报错让用户重试，体验很差
     * （实测 6 路同时创建时约 1/3 的批次会出现一条失败）。
     * 加这把锁把「取号 + 插入 + 提交」串行化，单实例部署下彻底不撞号；
     * 多实例部署时锁只在当前 JVM 生效，仍然靠唯一索引 + 重试兜底，不会写出脏数据。
     */
    private static final ReentrantLock CUSTOMER_NO_LOCK = new ReentrantLock();

    /** 私海：已分配给业务员 */
    private static final Integer POOL_STATUS_PRIVATE = 1;
    /** 公海：未分配，谁都能捞 */
    private static final Integer POOL_STATUS_PUBLIC = 2;

    /**
     * 客户池相关错误码，号段仍在 1_100_001_0xx（客户段）内。
     *
     * 为什么不放进 ErrorCodeConstants：那几个常量文件被多个板块共用，
     * 并发改动容易互相覆盖；这几个码只有本类用，就近定义反而更安全。
     */
    private static final ErrorCode CUSTOMER_POOL_LOGIN_REQUIRED =
            new ErrorCode(1_100_001_010, "未获取到当前登录人，请重新登录");
    private static final ErrorCode CUSTOMER_ASSIGN_USER_INVALID =
            new ErrorCode(1_100_001_011, "目标业务员不存在或已被禁用");
    private static final ErrorCode CUSTOMER_TRANSFER_SAME_USER =
            new ErrorCode(1_100_001_012, "原业务员与接手人不能是同一个人");
    private static final ErrorCode CUSTOMER_TRANSFER_FROM_INVALID =
            new ErrorCode(1_100_001_013, "原业务员不存在或已被禁用");
    /** 客户编号连续撞唯一索引（并发建客户时理论上可能 3 次都撞） */
    private static final ErrorCode CUSTOMER_NO_CONFLICT =
            new ErrorCode(1_100_001_014, "客户编号生成冲突，请重试");
    /** 当日 4 位序号用尽 */
    private static final ErrorCode CUSTOMER_NO_EXHAUSTED =
            new ErrorCode(1_100_001_015, "当天客户编号已用尽（超过 9999 个），请联系管理员");
    /** 手机号已被别的客户占用（同一客户只该有一条记录） */
    private static final ErrorCode CUSTOMER_PHONE_DUPLICATE =
            new ErrorCode(1_100_001_016, "该手机号已被其他客户占用，请确认是不是同一个人重复录入");
    /** 跨门店操作客户 */
    private static final ErrorCode CUSTOMER_NO_PERMISSION =
            new ErrorCode(1_100_001_017, "无权操作其他门店的客户");

    @Resource
    private CustomerMapper customerMapper;
    @Resource
    private ProjectMapper projectMapper;
    @Resource
    private ProjectTaskMapper projectTaskMapper;
    @Resource
    private PlanMapper planMapper;
    @Resource
    private EleContractMapper eleContractMapper;
    @Resource
    private VoucherMapper voucherMapper;
    @Resource
    private cn.iocoder.yudao.module.saas.dal.mysql.aftersale.AftersaleMapper aftersaleMapper;
    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private PlatformTransactionManager transactionManager;
    /**
     * 客户扩展字段（crm_field_def / crm_customer_field_value）
     *
     * 依赖方向是「客户 -> 字段」，反过来不成立：字段服务只碰自己两张表 + 不需要 CustomerService，
     * 所以不会出现 Spring 循环依赖。
     */
    @Resource
    private CustomerFieldService customerFieldService;

    /**
     * 创建客户
     *
     * 客户编号 = KH + yyyyMMdd + 4 位当日序号，序号取「当天最大号 + 1」。
     *
     * 并发处理是「重试」而不是加锁：
     *   - 两个事务同时查当天最大号时都看不到对方尚未提交的新行（PG 读已提交），
     *     所以即便 SELECT ... FOR UPDATE 也挡不住这种情况；
     *   - 真正保证唯一的是 uk_crm_customer_no（部分索引，只约束 deleted = 0）；
     *   - 因此用 TransactionTemplate 把「取号 + 插入」包成短事务，撞号时整个事务回滚
     *     后重新取号，最多 3 次。
     * 这里刻意不加 @Transactional：重试必须发生在事务「外面」，否则第一次失败会把
     * 外层事务标记成 rollback-only，后续重试也会一起回滚（PG 事务 abort 后不接受新语句）。
     */
    @Override
    public Long createCustomer(CustomerSaveReqVO reqVO) {
        // 1. 业务校验（手机号查重，新增时才拦 —— 见 validateCustomerForSave）
        validateCustomerForSave(reqVO, null);
        // 新建也要校验归属：之前只有 update/delete 拦，导致「不能改别人门店的客户，
        // 但可以往别人门店里塞新客户」—— 任何一把有 customer.create 授权的 key
        // 都能把客户写到 101/102/... 任意门店，然后再也管不到
        assertCustomerDept(reqVO.getDeptId());

        // 2. 转 DO，补客户编号与归属
        CustomerDO customer = BeanUtils.toBean(reqVO, CustomerDO.class);
        customer.setId(null);
        // 空字符串手机号必须落成 NULL：手机号唯一索引是 WHERE phone IS NOT NULL 的部分索引，
        // '' 也算一个值，两个「没填手机号」的客户就会互相撞索引（see uk_crm_customer_phone）
        if (customer.getPhone() != null && customer.getPhone().isBlank()) {
            customer.setPhone(null);
        }
        // 未指定负责人时落到当前登录人，并且一定同时进私海。
        // 之前这里不设 owner_id / pool_status，落库结果是 owner_id=NULL + pool_status=1
        //（1 是 DDL 默认值），客户既不属于任何人也不在公海：公海列表捞不到、
        //「今日新增未分配」也不计，列表页「未分配」和「私海」两列自相矛盾。
        // 只有连登录人都取不到（内部调用 / 定时任务）才落公海，与
        // crm-customer-pool-schema.sql 的回填口径一致：owner_id 为空 <=> pool_status = 2。
        Long ownerId = customer.getOwnerId() != null
                ? customer.getOwnerId() : SecurityFrameworkUtils.getLoginUserId();
        customer.setOwnerId(ownerId);
        customer.setPoolStatus(ownerId == null ? POOL_STATUS_PUBLIC : POOL_STATUS_PRIVATE);

        // 3. 取号 + 插入（串行取号；撞号仍保留新事务重试，兜住多实例部署）
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        for (int attempt = 1; ; attempt++) {
            // 锁必须包住 template.execute：提交发生在 execute 返回之后，
            // 只锁 lambda 内部的话，第二个线程会在第一个还没提交时读到旧的最大号
            CUSTOMER_NO_LOCK.lock();
            try {
                return template.execute(status -> {
                    customer.setCustomerNo(nextCustomerNo());
                    customerMapper.insert(customer);
                    // 扩展字段值必须和客户主表在同一个事务里落库：
                    // 客户插进去了、字段值没插进去，用户看到的是「填的内容丢了」，
                    // 而且没有任何报错（字段值是独立 KV 表，不会触发主表约束）
                    customerFieldService.saveCustomerFieldValues(customer.getId(), reqVO.getFieldValues());
                    return customer.getId();
                });
            } catch (DuplicateKeyException e) {
                // 撞的不一定是编号：手机号唯一索引也会抛 DuplicateKeyException，
                // 一律当编号冲突重试的话，用户会看到「客户编号生成冲突」这种驴唇不对马嘴的提示
                if (isPhoneConflict(e)) {
                    throw exception(CUSTOMER_PHONE_DUPLICATE);
                }
                if (attempt >= CUSTOMER_NO_MAX_ATTEMPTS) {
                    log.error("[createCustomer][客户编号连续 {} 次冲突] customerNo={}",
                            attempt, customer.getCustomerNo());
                    throw exception(CUSTOMER_NO_CONFLICT);
                }
                log.warn("[createCustomer][客户编号冲突，重试第 {} 次] customerNo={}",
                        attempt, customer.getCustomerNo());
                // 回滚后这一行不存在了，id 与编号都要清掉，下一轮重新生成
                customer.setId(null);
                customer.setCustomerNo(null);
                // 撞号说明有别的实例在同时抢号（本 JVM 内已被锁串行化），
                // 必须错开再重试，否则同一毫秒重算还是会算出同一个号
                backoffBeforeRetry(attempt);
            } finally {
                CUSTOMER_NO_LOCK.unlock();
            }
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateCustomer(CustomerSaveReqVO reqVO) {
        // 校验存在（同时拿到改前的状态，用来判断「这次状态是否真的动了」）
        CustomerDO existing = validateCustomerExists(reqVO.getId());
        // 先校验归属再改：updateById 只按 id 更新、不校验门店，不拦就是「知道 id 就能改
        // 别人门店的客户」—— 配合列表不传 deptId 就能抢单（完整度审查 Must fix #1）
        assertCustomerDept(existing.getDeptId());
        // 业务校验（排除自身；手机号查重，见 validateCustomerForSave 的说明）
        validateCustomerForSave(reqVO, reqVO.getId());
        CustomerDO updateObj = BeanUtils.toBean(reqVO, CustomerDO.class);
        // 客户编号不允许被前端改写
        updateObj.setCustomerNo(null);
        // 空字符串手机号必须落成 NULL，理由同 createCustomer（部分唯一索引把 '' 当成一个值）。
        // 代价是 updateById 会跳过 null，用户清空手机号时清不掉 —— 下面单独补一次显式置空。
        boolean clearPhone = reqVO.getPhone() != null && reqVO.getPhone().isBlank();
        if (clearPhone) {
            updateObj.setPhone(null);
        }
        // 表单上改归属人 = 一次分配：给了负责人就必须同时落私海。
        // 不这么做会出现「owner_id 有值但 pool_status 还是 2」的矛盾状态 —— 客户挂在某人名下
        // 却还躺在公海列表里，谁都能再捞一次，归属直接被打乱。
        if (updateObj.getOwnerId() != null) {
            updateObj.setPoolStatus(POOL_STATUS_PRIVATE);
        }
        // 状态变了就算一次跟进：客户域目前没有独立的「跟进记录」实体，
        // 状态推进（资源 -> 意向 -> 签约 / 流失）是唯一能代表「这次真的跟过」的动作。
        // last_follow_time 是将来「长期不跟进自动回收」的判定依据，不能是个永远为空、
        // 让回收任务只能退化成看 create_time 的字段。
        boolean statusChanged = reqVO.getStatus() != null
                && !Objects.equals(existing.getStatus(), reqVO.getStatus());
        if (statusChanged) {
            updateObj.setLastFollowTime(LocalDateTime.now());
        }
        // 从流失（4）重新改回其他状态时，清空丢单原因 / 说明 / 流失时间：
        // 客户被重新跟进后，旧的丢单结论不再成立。只在请求显式改了状态时处理，
        // 避免普通编辑把历史 lost 字段误清掉。
        boolean reactivated = statusChanged && reqVO.getStatus() != 4;
        customerMapper.updateById(updateObj);
        if (reactivated) {
            customerMapper.update(null, new LambdaUpdateWrapper<CustomerDO>()
                    .eq(CustomerDO::getId, reqVO.getId())
                    .set(CustomerDO::getLostReason, null)
                    .set(CustomerDO::getLostNote, null)
                    .set(CustomerDO::getLostTime, null)
                    .set(CustomerDO::getUpdateTime, LocalDateTime.now()));
        } else if (statusChanged && reqVO.getStatus() == 4 && existing.getLostTime() == null) {
            // 表单直接把状态改为流失：补写流失时间（专用「标记流失」接口会显式写入）
            customerMapper.update(null, new LambdaUpdateWrapper<CustomerDO>()
                    .eq(CustomerDO::getId, reqVO.getId())
                    .set(CustomerDO::getLostTime, LocalDateTime.now())
                    .set(CustomerDO::getUpdateTime, LocalDateTime.now()));
        }
        // updateById 跳过 null 字段：用户清空手机号时得单独置空，否则老号码留在库里，
        // 还会继续占着手机号唯一索引，导致这个号码没法给真正的新客户用
        if (clearPhone) {
            customerMapper.update(null, new LambdaUpdateWrapper<CustomerDO>()
                    .eq(CustomerDO::getId, reqVO.getId())
                    .set(CustomerDO::getPhone, null)
                    .set(CustomerDO::getUpdateTime, LocalDateTime.now()));
        }
        // 扩展字段值（按 key 覆盖）：fieldValues 为 null 时表示本次不动扩展字段，
        // 老版本前端 / 导入流程不带这个字段，不能因为「没传」就把已有值当清空
        customerFieldService.saveCustomerFieldValues(reqVO.getId(), reqVO.getFieldValues());
    }

    @Override
    public void deleteCustomer(Long id) {
        CustomerDO customer = validateCustomerExists(id);
        // 删除比编辑更危险：编辑错了还能改回来，删错了数据就没了。
        // updateCustomer 已经拦了跨店，删除不拦就是同一类洞的更大口子
        assertCustomerDept(customer.getDeptId());
        assertNoActiveBusiness(customer);
        customerMapper.deleteById(id);
        // 客户删了，扩展字段值留着就是孤儿行（客户表查不到、字段表还占着），
        // 而且导出/统计按字段值反查客户时会读出已删除客户的数据
        customerFieldService.deleteCustomerFieldValues(List.of(id));
    }

    /**
     * 批量删除
     *
     * 归属只能从库里读，不能信前端传的 id 列表 —— 先按 id 查出真实行再逐行校验。
     * 任何一个不过就整批拒绝（不做部分成功）：批量操作部分成功最坑，
     * 用户看到「删除失败」会以为一条都没删，实际删了一半；和 fix-iot 的 batchBind 同一口径。
     */
    @Override
    public void deleteCustomerList(Collection<Long> ids) {
        List<Long> idList = distinctIds(ids);
        if (idList.isEmpty()) {
            return;
        }
        // 不存在 / 已删除的 id 直接跳过（重复点删除、清理脚本都会传旧 id），
        // 只对真实存在的行做归属校验
        for (CustomerDO customer : customerMapper.selectByIds(idList)) {
            assertCustomerDept(customer.getDeptId());
            // 批量删除也要校验未完结业务，否则「单删拦住、批删漏过」等于没拦
            assertNoActiveBusiness(customer);
        }
        customerMapper.deleteByIds(idList);
        // 批量删除同样要清扩展字段值，理由见 deleteCustomer
        customerFieldService.deleteCustomerFieldValues(idList);
    }

    /** 未完结工单：1 待派单 / 2 待接收 / 3 服务中 */
    private static final java.util.List<Integer> ACTIVE_AFTERSALE_STATUS = java.util.List.of(1, 2, 3);
    /** 进行中项目：1 待开工 / 2 施工中 */
    private static final java.util.List<Integer> ACTIVE_PROJECT_STATUS = java.util.List.of(1, 2);

    /**
     * 删客户前挡住「还有未完结业务」
     *
     * 为什么要在这一层拦：
     *   工单与项目只存 customer_id，不冗余客户名。客户一删，售后列表就查不到客户，
     *   师傅上门拿不到地址电话；项目也成了没有甲方的项目。
     *   已完结的允许删 —— 历史数据该留着，那是干过活的证据。
     *
     * 为什么不级联删除：级联删比孤儿数据更危险，删客户顺手删掉工单和项目，
     * 出事无法回溯。宁可让用户先处理完业务。
     */
    private void assertNoActiveBusiness(CustomerDO customer) {
        Long projects = projectMapper.selectCount(new LambdaQueryWrapperX<ProjectDO>()
                .eq(ProjectDO::getCustomerId, customer.getId())
                .in(ProjectDO::getStatus, ACTIVE_PROJECT_STATUS));
        if (projects != null && projects > 0) {
            throw exception(CUSTOMER_HAS_ACTIVE_PROJECT, customer.getName(), projects);
        }
        Long aftersales = aftersaleMapper.selectCount(new LambdaQueryWrapperX<AftersaleDO>()
                .eq(AftersaleDO::getCustomerId, customer.getId())
                .in(AftersaleDO::getStatus, ACTIVE_AFTERSALE_STATUS));
        if (aftersales != null && aftersales > 0) {
            throw exception(CUSTOMER_HAS_ACTIVE_AFTERSALE, customer.getName(), aftersales);
        }
        // 方案 / 合同 / 收款只存 customer_id，客户一删就变成悬空引用：
        // 方案列表显示不出客户、合同甲方为空、收款对不上人。
        // 已完结项目允许删的口径不变（历史留痕），但这三类下游数据必须先处理。
        Long plans = planMapper.selectCount(PlanDO::getCustomerId, customer.getId());
        Long contracts = eleContractMapper.selectCount(EleContractDO::getCustomerId, customer.getId());
        Long vouchers = voucherMapper.selectCount(VoucherDO::getCustomerId, customer.getId());
        if ((plans != null && plans > 0)
                || (contracts != null && contracts > 0)
                || (vouchers != null && vouchers > 0)) {
            throw exception(CUSTOMER_HAS_DOWNSTREAM_REFERENCE,
                    customer.getName(), plans, contracts, vouchers);
        }
    }

    @Override
    public CustomerDO getCustomer(Long id) {
        CustomerDO customer = customerMapper.selectById(id);
        if (customer == null) {
            return null;
        }
        // v1.1.2：直读 PII 前补部门归属校验，跨门店 / 空部门走业务错误码 CUSTOMER_NO_PERMISSION，
        // 不裸抛 500。内部调用方（AgentChatLoop / CustomerUpdateTool）按既有 catch 兜底跳过。
        assertCustomerDept(customer.getDeptId());
        return customer;
    }

    @Override
    public PageResult<CustomerDO> getCustomerPage(CustomerPageReqVO reqVO) {
        // 前端不传 deptId 不等于「不限部门」：收束到当前登录人的门店。
        // 不收束的话，示例门店甲打开列表就能翻到示例门店乙全部客户的手机号，再点编辑改 ownerId
        // 即完成抢单（完整度审查 Must fix #1）。超管不受影响，规则见 DeptScopeUtils。
        reqVO.setDeptId(DeptScopeUtils.resolveScopeDeptId(reqVO.getDeptId()));
        return customerMapper.selectPage(reqVO);
    }

    @Override
    public List<CustomerDO> getCustomerList(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        // v1.1.2：批量直读按读侧范围过滤，只回填当前登录人可见门店的客户；
        // 范围外 / 空部门客户不出现在回填结果里（与 canOperateCustomer 同口径）。
        return customerMapper.selectByIds(ids).stream()
                .filter(this::canOperateCustomer)
                .toList();
    }

    // ==================== 客户池 ====================

    @Override
    public PageResult<CustomerDO> getPoolPage(CustomerPoolPageReqVO reqVO) {
        // 公海原来是彻底不按门店过滤的：任何账号都能翻到全租户的公海客户。
        // 公海是「本店没人认领的线索」，跨店可见等于把别的店的线索白送出去。
        reqVO.setDeptId(DeptScopeUtils.resolveScopeDeptId(reqVO.getDeptId()));
        return customerMapper.selectPoolPage(reqVO);
    }

    /**
     * 捞取公海客户
     *
     * 逐条 update 而不是一条 batch：update 的 where 里带 pool_status=2，
     * 影响行数就是「真正捞到」的条数 —— 两个人同时点捞取时，先到的赢，
     * 后到的会拿到 0 行并落到失败明细，不会出现一条客户两个 owner。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public CustomerBatchResultVO claimPoolCustomers(Collection<Long> ids) {
        Long loginUserId = SecurityFrameworkUtils.getLoginUserId();
        if (loginUserId == null) {
            throw exception(CUSTOMER_POOL_LOGIN_REQUIRED);
        }
        List<Long> idList = distinctIds(ids);
        if (idList.isEmpty()) {
            return CustomerBatchResultVO.of(0, new ArrayList<>());
        }
        Map<Long, CustomerDO> existsMap = indexById(customerMapper.selectByIds(idList));

        LocalDateTime now = LocalDateTime.now();
        int success = 0;
        List<String> details = new ArrayList<>();
        for (Long id : idList) {
            CustomerDO customer = existsMap.get(id);
            if (customer == null) {
                details.add("客户#" + id + " 不存在或已删除");
                continue;
            }
            // 只能捞本部门（含下级）的公海客户，跨店捞取会把别家线索抢走
            if (!canOperateCustomer(customer)) {
                details.add("客户#" + id + " 不属于你的部门，无法捞取");
                continue;
            }
            if (!POOL_STATUS_PUBLIC.equals(customer.getPoolStatus())) {
                details.add("客户#" + id + " 不在公海，无法捞取");
                continue;
            }
            int rows = customerMapper.update(null, new LambdaUpdateWrapper<CustomerDO>()
                    .eq(CustomerDO::getId, id)
                    .eq(CustomerDO::getPoolStatus, POOL_STATUS_PUBLIC)
                    .set(CustomerDO::getOwnerId, loginUserId)
                    .set(CustomerDO::getPoolStatus, POOL_STATUS_PRIVATE)
                    .set(CustomerDO::getAssignTime, now)
                    // 实体更新才会走 MetaObjectHandler 的 updateFill，wrapper 更新不会，
                    // 不显式 set 这单在审计上永远停在创建时间
                    .set(CustomerDO::getUpdateTime, now));
            if (rows > 0) {
                success++;
            } else {
                details.add("客户#" + id + " 刚被其他人捞取");
            }
        }
        return CustomerBatchResultVO.of(success, details);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CustomerBatchResultVO assignCustomers(Collection<Long> ids, Long ownerId) {
        validateUserEnabled(ownerId, CUSTOMER_ASSIGN_USER_INVALID);
        List<Long> idList = distinctIds(ids);
        if (idList.isEmpty()) {
            return CustomerBatchResultVO.of(0, new ArrayList<>());
        }
        Map<Long, CustomerDO> existsMap = indexById(customerMapper.selectByIds(idList));

        LocalDateTime now = LocalDateTime.now();
        int success = 0;
        List<String> details = new ArrayList<>();
        for (Long id : idList) {
            CustomerDO customer = existsMap.get(id);
            if (customer == null) {
                details.add("客户#" + id + " 不存在或已删除");
                continue;
            }
            // 只能分配本部门（含下级）的客户
            if (!canOperateCustomer(customer)) {
                details.add("客户#" + id + " 不属于你的部门，无法分配");
                continue;
            }
            // 分配不限制「必须在公海」：私海客户换人（原业务员休假、区域调整）也走这里
            int rows = customerMapper.update(null, new LambdaUpdateWrapper<CustomerDO>()
                    .eq(CustomerDO::getId, id)
                    .set(CustomerDO::getOwnerId, ownerId)
                    .set(CustomerDO::getPoolStatus, POOL_STATUS_PRIVATE)
                    .set(CustomerDO::getAssignTime, now)
                    .set(CustomerDO::getUpdateTime, now));
            if (rows > 0) {
                success++;
            } else {
                details.add("客户#" + id + " 分配失败");
            }
        }
        return CustomerBatchResultVO.of(success, details);
    }

    /**
     * 退回公海
     *
     * 用 wrapper.set 显式把 owner_id 置 null：MP 的实体更新默认跳过 null 字段，
     * 靠 updateObj.setOwnerId(null) 永远清不掉归属人。
     * release_time 必须在这里写：客户池要按「这条线索在公海躺了多久」决定先捞谁，
     * assign_time 是分配时间、create_time 是录入门店的日期，都不能代替它。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public CustomerBatchResultVO releaseCustomers(Collection<Long> ids) {
        List<Long> idList = distinctIds(ids);
        if (idList.isEmpty()) {
            return CustomerBatchResultVO.of(0, new ArrayList<>());
        }
        Map<Long, CustomerDO> existsMap = indexById(customerMapper.selectByIds(idList));

        LocalDateTime now = LocalDateTime.now();
        int success = 0;
        List<String> details = new ArrayList<>();
        for (Long id : idList) {
            CustomerDO customer = existsMap.get(id);
            if (customer == null) {
                details.add("客户#" + id + " 不存在或已删除");
                continue;
            }
            // 只能退回本部门（含下级）的客户
            if (!canOperateCustomer(customer)) {
                details.add("客户#" + id + " 不属于你的部门，无法退回");
                continue;
            }
            if (POOL_STATUS_PUBLIC.equals(customer.getPoolStatus())) {
                details.add("客户#" + id + " 已在公海");
                continue;
            }
            int oldReclaim = customer.getReclaimCount() == null ? 0 : customer.getReclaimCount();
            int rows = customerMapper.update(null, new LambdaUpdateWrapper<CustomerDO>()
                    .eq(CustomerDO::getId, id)
                    .set(CustomerDO::getOwnerId, null)
                    .set(CustomerDO::getPoolStatus, POOL_STATUS_PUBLIC)
                    .set(CustomerDO::getReclaimCount, oldReclaim + 1)
                    .set(CustomerDO::getReleaseTime, now)
                    .set(CustomerDO::getUpdateTime, now));
            if (rows > 0) {
                success++;
            } else {
                details.add("客户#" + id + " 退回失败");
            }
        }
        return CustomerBatchResultVO.of(success, details);
    }

    @Override
    public CustomerPoolStatVO getPoolStat() {
        CustomerPoolStatVO stat = new CustomerPoolStatVO();
        stat.setPoolCount(nvl(customerMapper.selectCountByPoolStatus(POOL_STATUS_PUBLIC)));
        stat.setPrivateCount(nvl(customerMapper.selectCountByPoolStatus(POOL_STATUS_PRIVATE)));
        Long loginUserId = SecurityFrameworkUtils.getLoginUserId();
        stat.setMyCount(loginUserId == null ? 0L : nvl(customerMapper.selectCountByOwnerId(loginUserId)));
        // 「今日新增未分配」= 今天建的、现在还在公海里的
        stat.setUnassignedToday(nvl(customerMapper.selectCountPoolCreatedAfter(LocalDate.now().atStartOfDay())));
        return stat;
    }

    // ==================== 离职转移 ====================

    @Override
    public CustomerTransferResultVO previewTransfer(CustomerTransferReqVO reqVO) {
        validateTransferReq(reqVO);
        List<Long> customerIds = Boolean.TRUE.equals(reqVO.getTransferCustomer())
                ? idsOf(scopedCustomersByOwner(reqVO.getFromUserId()))
                : List.of();
        long customerCount = customerIds.size();
        long projectCount = 0L;
        long taskCount = 0L;
        if (Boolean.TRUE.equals(reqVO.getTransferProject())) {
            Long count = projectMapper.selectCount(buildTransferProjectQuery(reqVO.getFromUserId(), customerIds));
            projectCount = nvl(count);
            // 任务按「负责人」统计，和 updateOwnerId 的 where 完全一致，
            // 所以预览数 = 实际转移数（除非预览与执行之间又有人改了任务）
            taskCount = nvl(projectTaskMapper.selectCountByOwnerId(reqVO.getFromUserId()));
        }
        return new CustomerTransferResultVO(customerCount, projectCount, taskCount);
    }

    /**
     * 离职转移
     *
     * 顺序：先转项目再转客户 —— 项目匹配条件里要用「原业务员名下的客户 id」，
     * 先改客户会让这批 id 变成接手人的，匹配结果就错了。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public CustomerTransferResultVO transferCustomers(CustomerTransferReqVO reqVO) {
        validateTransferReq(reqVO);
        Long fromUserId = reqVO.getFromUserId();
        Long toUserId = reqVO.getToUserId();
        boolean transferCustomer = Boolean.TRUE.equals(reqVO.getTransferCustomer());
        boolean transferProject = Boolean.TRUE.equals(reqVO.getTransferProject());
        if (!transferCustomer && !transferProject) {
            return new CustomerTransferResultVO(0L, 0L, 0L);
        }

        // 离职转移同样只能动本部门（含下级）的客户：别的门店的人离职不该由本店接手
        List<Long> customerIds = idsOf(scopedCustomersByOwner(fromUserId));

        // 1. 项目：把「他当项目经理的项目」和「他名下客户的项目（尚未指定经理）」一起换人
        long projectCount = 0L;
        long taskCount = 0L;
        if (transferProject) {
            int rows = projectMapper.update(null, new LambdaUpdateWrapper<ProjectDO>()
                    .set(ProjectDO::getManagerId, toUserId)
                    .and(w -> {
                        w.eq(ProjectDO::getManagerId, fromUserId);
                        if (!customerIds.isEmpty()) {
                            w.or(x -> x.in(ProjectDO::getCustomerId, customerIds)
                                    .isNull(ProjectDO::getManagerId));
                        }
                    }));
            projectCount = rows;

            // 2. 施工任务：只换负责人，不动状态/时间。
            // 不转任务的话，原业务员名下几十条待办还挂在他头上，
            // 接手人打开「我的待办」看不到这些活 —— 等于活丢了。
            // 任务按 owner_id 全量转，不受上面项目匹配条件限制：
            // 他可能只是某个项目里的施工负责人（项目经理另有其人）。
            taskCount = projectTaskMapper.updateOwnerId(fromUserId, toUserId);
        }

        // 3. 客户：只改归属人，pool_status 保持私海（能被转移的客户本来就有主）
        long customerCount = 0L;
        if (transferCustomer && !customerIds.isEmpty()) {
            LocalDateTime now = LocalDateTime.now();
            int rows = customerMapper.update(null, new LambdaUpdateWrapper<CustomerDO>()
                    .in(CustomerDO::getId, customerIds)
                    .set(CustomerDO::getOwnerId, toUserId)
                    .set(CustomerDO::getPoolStatus, POOL_STATUS_PRIVATE)
                    .set(CustomerDO::getAssignTime, now)
                    .set(CustomerDO::getUpdateTime, now));
            customerCount = rows;
        }

        log.info("[transferCustomers][{} -> {} 客户 {} 个，项目 {} 个，任务 {} 条]",
                fromUserId, toUserId, customerCount, projectCount, taskCount);
        return new CustomerTransferResultVO(customerCount, projectCount, taskCount);
    }

    @Override
    public Map<Long, String> getUserNicknameMap(Collection<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        List<AdminUserRespDTO> users = adminUserApi.getUserList(userIds);
        Map<Long, String> result = new HashMap<>();
        if (users == null) {
            return result;
        }
        for (AdminUserRespDTO user : users) {
            if (user != null && user.getId() != null) {
                result.put(user.getId(), user.getNickname());
            }
        }
        return result;
    }

    // ==================== 私有方法 ====================

    /** 当前登录人能否操作这个客户（部门范围，超管放行） */
    private boolean canOperateCustomer(CustomerDO customer) {
        if (customer == null) {
            return true;
        }
        try {
            DeptScopeUtils.assertSameDept(customer.getDeptId());
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /** 某人名下、且在当前登录人部门范围内的客户 */
    private List<CustomerDO> scopedCustomersByOwner(Long ownerId) {
        if (ownerId == null) {
            return List.of();
        }
        return customerMapper.selectListByOwnerId(ownerId).stream()
                .filter(this::canOperateCustomer)
                .toList();
    }

    /**
     * 撞号后的退避：固定阶梯 + 随机抖动（30~100ms、60~130ms）
     *
     * 纯固定 sleep 不行：并发失败的几个请求会同时醒来，又同时算出同一个号。
     * 抖动窗口要大于「取号 + 插入」一次往返的耗时（实测 10~20ms），
     * 这样同一批里先醒的那个提交后，后醒的就能查到新的最大值。
     */
    private static void backoffBeforeRetry(int attempt) {
        try {
            Thread.sleep(30L * attempt + ThreadLocalRandom.current().nextLong(70));
        } catch (InterruptedException e) {
            // 恢复中断标记，让上层决定怎么处理；这里不吞掉中断语义
            Thread.currentThread().interrupt();
        }
    }

    /** 校验存在并返回改前的 DO：updateCustomer 要用它判断 status 是否真的变了 */
    private CustomerDO validateCustomerExists(Long id) {
        CustomerDO customer = id == null ? null : customerMapper.selectById(id);
        if (customer == null) {
            throw exception(CUSTOMER_NOT_EXISTS);
        }
        return customer;
    }

    /**
     * 保存前的业务校验
     *
     * 这里只做「拦得住错误」的校验，不做过度约束：
     *  - 部门必填（数据权限的锚点，没有部门就无法按三级组织隔离）
     *  - 手机号若填了，必须合法
     *  - 手机号全局唯一（同一个人只该有一条客户记录）
     *
     * 为什么从「同门店同名」换成「手机号唯一」（完整度审查 Should fix #16）：
     *  - 重名是合法的：同门店两个都叫「张伟」的客户完全可能，拦掉第二个是误伤；
     *  - 手机号相同才是同一个人：销售 A 录「张伟/13800138000」、B 录「张伟先 生/13800138000」
     *    以前能双双通过，同一客户两条记录、两份方案，对账时没人说得清哪条是真的。
     * 手机号为空不校验（没手机号的客户不构成重复，唯一索引也是 WHERE phone IS NOT NULL）。
     */
    private void validateCustomerForSave(CustomerSaveReqVO reqVO, Long excludeId) {
        if (reqVO.getDeptId() == null) {
            throw exception(CUSTOMER_DEPT_REQUIRED);
        }
        boolean hasPhone = reqVO.getPhone() != null && !reqVO.getPhone().isBlank();
        if (hasPhone && !PHONE_PATTERN.matcher(reqVO.getPhone().trim()).matches()) {
            throw exception(CUSTOMER_PHONE_INVALID);
        }
        if (hasPhone) {
            // tenant_id 由租户拦截器自动追加，deleted = 0 由 @TableLogic 自动追加，这里不手写
            Long samePhone = customerMapper.selectCount(new LambdaQueryWrapperX<CustomerDO>()
                    .eq(CustomerDO::getPhone, reqVO.getPhone().trim())
                    .neIfPresent(CustomerDO::getId, excludeId));
            if (samePhone != null && samePhone > 0) {
                throw exception(CUSTOMER_PHONE_DUPLICATE);
            }
        }
    }

    /**
     * 校验这条客户是否属于当前登录人的门店
     *
     * DeptScopeUtils 抛的是通用 IllegalArgumentException（多个域共用），
     * 这里转成客户域自己的错误码，前端才能拿到「无权操作其他门店的客户」而不是一句泛化参数错误。
     * 只做「翻译」，不吞异常语义：越权就是越权，不会降级成成功。
     */
    private void assertCustomerDept(Long dataDeptId) {
        try {
            DeptScopeUtils.assertSameDept(dataDeptId);
        } catch (IllegalArgumentException e) {
            throw exception(CUSTOMER_NO_PERMISSION);
        }
    }

    /**
     * 这次唯一索引冲突是不是手机号撞的
     *
     * PG 的报错里带索引名（duplicate key value violates unique constraint "uk_crm_customer_phone"），
     * 只能按名字判断：JDBC 不把「哪个约束」结构化暴露出来。
     * 判不出来的走编号冲突重试，最多浪费两次重试，不会误报成手机号重复。
     */
    private static boolean isPhoneConflict(DuplicateKeyException e) {
        String message = e.getMessage();
        return message != null && message.contains(CUSTOMER_PHONE_UK_NAME);
    }

    /** 离职转移的入参校验：不能自己转给自己，两边都必须是启用状态的用户 */
    private void validateTransferReq(CustomerTransferReqVO reqVO) {
        if (reqVO.getFromUserId() != null && reqVO.getFromUserId().equals(reqVO.getToUserId())) {
            throw exception(CUSTOMER_TRANSFER_SAME_USER);
        }
        validateUserEnabled(reqVO.getFromUserId(), CUSTOMER_TRANSFER_FROM_INVALID);
        validateUserEnabled(reqVO.getToUserId(), CUSTOMER_ASSIGN_USER_INVALID);
    }

    /** 用户在 system_users 里存在且未被禁用（status=0） */
    private void validateUserEnabled(Long userId, ErrorCode errorCode) {
        if (userId == null) {
            throw exception(errorCode);
        }
        AdminUserRespDTO user = adminUserApi.getUser(userId);
        if (user == null || !CommonStatusEnum.isEnable(user.getStatus())) {
            throw exception(errorCode);
        }
    }

    /**
     * 离职转移里「要换项目经理的项目」匹配条件
     *
     * a) 项目经理就是他 或
     * b) 项目属于他名下的客户，且项目还没指定项目经理
     *
     * 不用「客户属于他就全转」：那样会把别人正在带的项目抢过来，
     * 客户换了归属人但项目早就交给别人做，是很常见的情况。
     * 注意：previewTransfer 与 transferCustomers 必须用同一套条件，否则预览数和实际数对不上。
     */
    private LambdaQueryWrapperX<ProjectDO> buildTransferProjectQuery(Long fromUserId, List<Long> customerIds) {
        LambdaQueryWrapperX<ProjectDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.and(w -> {
            w.eq(ProjectDO::getManagerId, fromUserId);
            if (!customerIds.isEmpty()) {
                w.or(x -> x.in(ProjectDO::getCustomerId, customerIds)
                        .isNull(ProjectDO::getManagerId));
            }
        });
        return wrapper;
    }

    /** 去重 + 去掉 null，保持前端勾选顺序 */
    private static List<Long> distinctIds(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        Set<Long> set = new LinkedHashSet<>();
        for (Long id : ids) {
            if (id != null) {
                set.add(id);
            }
        }
        return new ArrayList<>(set);
    }

    /** 按 id 建索引，避免循环里 selectById 打 N 次库 */
    private static Map<Long, CustomerDO> indexById(List<CustomerDO> customers) {
        Map<Long, CustomerDO> map = new HashMap<>();
        if (customers == null) {
            return map;
        }
        for (CustomerDO customer : customers) {
            map.put(customer.getId(), customer);
        }
        return map;
    }

    private static List<Long> idsOf(List<CustomerDO> customers) {
        List<Long> ids = new ArrayList<>();
        if (customers == null) {
            return ids;
        }
        for (CustomerDO customer : customers) {
            if (customer.getId() != null) {
                ids.add(customer.getId());
            }
        }
        return ids;
    }

    private static long nvl(Long value) {
        return value == null ? 0L : value;
    }

    /**
     * 生成客户编号：KH + 年月日 + 4 位当日序号
     *
     * 序号取「当天最大编号 + 1」，不是「全表行数 + 1」。
     * 原来用 selectCount(null) 算序号，删掉任意一个客户后行数回落，下一个新客户就会
     * 算出一个早已用过的号，直接撞 uk_crm_customer_no —— 库里 KH202610280014
     * 有 5 条 deleted=1 的记录，就是被反复算出来的同一个号。
     *
     * 唯一索引是 WHERE deleted = 0 的部分索引，所以这里只看未删的行：
     * 已删客户的号可以安全复用，与索引口径一致（@TableLogic 会自动补 deleted = 0）。
     *
     * 并发说明：两个事务可能取到同一个最大号，由唯一索引兜底，
     * 外层 createCustomer 捕获 DuplicateKeyException 后重新取号重试。
     * 序号用尽时显式报错，绝不 %9999 回绕 —— 回绕一定撞号。
     */
    private String nextCustomerNo() {
        String prefix = CUSTOMER_NO_PREFIX + LocalDate.now().format(NO_DATE_FMT);
        // 编号是定长（KH + 8 位日期 + 4 位序号），同前缀内按字符串倒序即数值倒序
        List<CustomerDO> lasts = customerMapper.selectList(new LambdaQueryWrapperX<CustomerDO>()
                .likeRight(CustomerDO::getCustomerNo, prefix)
                .orderByDesc(CustomerDO::getCustomerNo)
                .last("LIMIT 1"));
        int seq = 1;
        if (!lasts.isEmpty()) {
            String lastNo = lasts.get(0).getCustomerNo();
            if (lastNo != null && lastNo.length() > prefix.length()) {
                try {
                    seq = Integer.parseInt(lastNo.substring(prefix.length())) + 1;
                } catch (NumberFormatException e) {
                    // 只有人工塞过非法编号才会走到这里；重新取 0001，撞号由重试兜底
                    log.warn("[nextCustomerNo][编号后缀非数字，序号从 1 重新开始] customerNo={}", lastNo);
                }
            }
        }
        if (seq > CUSTOMER_NO_MAX_SEQ) {
            // 与其生成 5 位破坏格式，不如让管理员知道当天量已经超出设计
            log.error("[nextCustomerNo][当日客户编号已用尽] prefix={}", prefix);
            throw exception(CUSTOMER_NO_EXHAUSTED);
        }
        return prefix + String.format("%04d", seq);
    }
}
