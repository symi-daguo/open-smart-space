/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.aftersale;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.saas.controller.admin.aftersale.vo.AftersaleActionReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.aftersale.vo.AftersaleLogRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.aftersale.vo.AftersalePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.aftersale.vo.AftersaleRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.aftersale.vo.AftersaleSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.aftersale.vo.AftersaleStatRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.VoucherSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.aftersale.AftersaleDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.aftersale.AftersaleLogDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.aftersale.AftersaleSolutionDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.aftersale.AftersaleTypeDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerDO;
import cn.iocoder.yudao.module.saas.dal.mysql.aftersale.AftersaleLogMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.aftersale.AftersaleMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.aftersale.AftersaleSolutionMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.aftersale.AftersaleTypeMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.customer.CustomerMapper;
import cn.iocoder.yudao.module.saas.service.finance.VoucherService;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.AftersaleErrorCode.*;

/**
 * 售后工单 Service 实现
 *
 * 这个类的核心是状态机，CRUD 只是外围：
 *
 *   1 待派单 → 2 待接收 → 3 服务中 → 4 已完成 → 5 已关单
 *                  ↓           ↓
 *               退回 1      退回 1
 *   0 已取消（只能从 1 / 2 取消）
 *
 * 三件事必须一起发生，所以全部在一个事务里：
 *   改状态 + 回填时间字段 + 写 crm_aftersale_log。
 * 少写一条日志，事后就没法回答「这单到底是谁接的」。
 *
 * 工单号的并发处理见 createAftersale 的注释。
 */
@Service
@Validated
@Slf4j
public class AftersaleServiceImpl implements AftersaleService {

    /** 0 已取消 1 待派单 2 待接收 3 服务中 4 已完成 5 已关单 */
    public static final int STATUS_CANCELLED = 0;
    public static final int STATUS_PENDING_ASSIGN = 1;
    public static final int STATUS_PENDING_ACCEPT = 2;
    public static final int STATUS_IN_SERVICE = 3;
    public static final int STATUS_FINISHED = 4;
    public static final int STATUS_CLOSED = 5;

    public static final int URGENCY_NORMAL = 1;
    public static final int URGENCY_URGENT = 2;

    public static final int SOURCE_CUSTOMER = 1;

    private static final String TICKET_NO_PREFIX = "AS";
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final BigDecimal ZERO = BigDecimal.ZERO;
    /** 单号撞了重试几次：正常并发下第一次就能过，重试只兜「两个事务同时算到同一个序号」 */
    private static final int TICKET_NO_MAX_ATTEMPTS = 3;

    /** 凭证收支类型：1 收入 2 支出（与 fin_voucher.biz_type 一致） */
    private static final int VOUCHER_BIZ_INCOME = 1;
    private static final int VOUCHER_BIZ_EXPENSE = 2;
    /** 售后结算落到财务时的类别口径：都不归入现有细分（回款/预收、采购/人工/材料/差旅），用「其他」+ 备注说明 */
    private static final String VOUCHER_INCOME_TYPE = "其他";
    private static final String VOUCHER_EXPENSE_TYPE = "其他";

    private static final Map<Integer, String> STATUS_LABELS = Map.of(
            STATUS_CANCELLED, "已取消",
            STATUS_PENDING_ASSIGN, "待派单",
            STATUS_PENDING_ACCEPT, "待接收",
            STATUS_IN_SERVICE, "服务中",
            STATUS_FINISHED, "已完成",
            STATUS_CLOSED, "已关单");

    /**
     * 状态机：当前状态 → 允许的动作
     *
     * 写成「按状态查动作」而不是「按动作查状态」，是因为错误信息要从当前状态出发：
     * 「待接收的工单不能直接完成」比「完成动作不允许」有用得多。
     * 新增动作只改这一个 Map + 一个 switch 分支，不会漏掉某个 if。
     */
    private static final Map<Integer, Set<Action>> ALLOWED_ACTIONS = Map.of(
            STATUS_CANCELLED, Set.<Action>of(),
            STATUS_PENDING_ASSIGN, Set.of(Action.ASSIGN, Action.CANCEL),
            STATUS_PENDING_ACCEPT, Set.of(Action.ACCEPT, Action.REJECT, Action.CANCEL),
            STATUS_IN_SERVICE, Set.of(Action.ARRIVE, Action.FINISH, Action.REJECT),
            STATUS_FINISHED, Set.of(Action.CLOSE),
            STATUS_CLOSED, Set.<Action>of());

    @Resource
    private AftersaleMapper ticketMapper;
    @Resource
    private AftersaleLogMapper logMapper;
    @Resource
    private AftersaleTypeMapper typeMapper;
    @Resource
    private AftersaleSolutionMapper solutionMapper;
    @Resource
    private CustomerMapper customerMapper;
    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private VoucherService voucherService;
    @Resource
    private PlatformTransactionManager transactionManager;

    // ==================== 写 ====================

    /**
     * 创建工单
     *
     * 工单号 = AS + yyyyMMdd + 4 位当日序号，序号取「当天最大号 + 1」。
     *
     * 并发处理是「重试」而不是单纯加锁：
     *   - 两个事务同时查当天最大号时，都看不到对方还没提交的新行（PG 读已提交），
     *     所以 SELECT ... FOR UPDATE 只能锁住已提交的最后一行，挡不住这种情况；
     *   - 真正能保证唯一的是 uk_crm_aftersale_no 唯一索引，撞了会抛 DuplicateKeyException；
     *   - 因此这里用 TransactionTemplate 把「取号 + 插入 + 写日志」包成一个短事务，
     *     撞号时整个事务回滚，再取一次号重试（最多 3 次）。
     * 这里刻意不加 @Transactional：重试必须发生在事务「外面」，否则第一次的失败
     * 会把外层事务标记成 rollback-only，后面重试也会一起回滚。
     */
    @Override
    public Long createAftersale(AftersaleSaveReqVO reqVO) {
        return doCreateAftersale(reqVO, true);
    }

    @Override
    public Long createAftersaleBySystem(AftersaleSaveReqVO reqVO) {
        return doCreateAftersale(reqVO, false);
    }

    /**
     * 建单主流程
     *
     * @param checkScope 是否校验当前登录人的部门范围（系统联动传 false：没有登录上下文）
     */
    private Long doCreateAftersale(AftersaleSaveReqVO reqVO, boolean checkScope) {
        CustomerDO customer = validateCustomer(reqVO.getCustomerId());
        validateType(reqVO.getTypeId());
        validateUrgency(reqVO.getUrgency());

        AftersaleDO ticket = BeanUtils.toBean(reqVO, AftersaleDO.class);
        ticket.setId(null);
        ticket.setTicketNo(null);
        ticket.setImagesJson(toJsonArray(reqVO.getImages()));
        ticket.setStatus(STATUS_PENDING_ASSIGN);
        ticket.setUrgency(reqVO.getUrgency() == null ? URGENCY_NORMAL : reqVO.getUrgency());
        ticket.setSource(reqVO.getSource() == null ? SOURCE_CUSTOMER : reqVO.getSource());
        ticket.setCostAmount(ZERO);
        ticket.setFeeAmount(ZERO);
        ticket.setIsFree(false);
        fillContactFromCustomer(ticket, customer);
        // 工单跟着客户走：归属部门取客户部门，客户没挂部门时退回登录人部门
        if (checkScope) {
            assertCustomerInScope(customer);
        }
        ticket.setDeptId(resolveTicketDeptId(customer));

        TransactionTemplate template = new TransactionTemplate(transactionManager);
        for (int attempt = 1; ; attempt++) {
            try {
                Long ticketId = template.execute(status -> {
                    ticket.setTicketNo(nextTicketNo());
                    ticketMapper.insert(ticket);
                    writeLog(ticket.getId(), Action.CREATE, null, STATUS_PENDING_ASSIGN, reqVO.getRemark());
                    return ticket.getId();
                });
                return ticketId;
            } catch (DuplicateKeyException e) {
                if (attempt >= TICKET_NO_MAX_ATTEMPTS) {
                    log.error("[createAftersale][工单号连续 {} 次冲突] ticketNo={}", attempt, ticket.getTicketNo());
                    throw exception(TICKET_NO_CONFLICT);
                }
                log.warn("[createAftersale][工单号冲突，重试第 {} 次] ticketNo={}", attempt, ticket.getTicketNo());
                // 回滚后这一行不存在了，id 与单号都要清掉，下一轮重新生成
                ticket.setId(null);
                ticket.setTicketNo(null);
            }
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateAftersale(AftersaleSaveReqVO reqVO) {
        AftersaleDO exists = validateTicket(reqVO.getId());
        if (!Objects.equals(exists.getStatus(), STATUS_PENDING_ASSIGN)) {
            throw exception(TICKET_UPDATE_FORBIDDEN, statusLabel(exists.getStatus()));
        }
        CustomerDO customer = validateCustomer(reqVO.getCustomerId());
        validateType(reqVO.getTypeId());
        validateUrgency(reqVO.getUrgency());
        // 换客户等于换归属部门，必须同步校验新客户是否在当前数据范围内
        assertCustomerInScope(customer);

        AftersaleDO updateObj = BeanUtils.toBean(reqVO, AftersaleDO.class);
        // 单号与状态都不允许通过编辑接口改；images 显式编码（空数组也要落 "[]"，不能留 null）
        updateObj.setTicketNo(null);
        updateObj.setStatus(null);
        updateObj.setImagesJson(toJsonArray(reqVO.getImages()));
        updateObj.setDeptId(resolveTicketDeptId(customer));
        fillContactFromCustomer(updateObj, customer);
        ticketMapper.updateById(updateObj);

        // updateById 会忽略 null：用户把「关联项目」清空时，project_id 会留在库里，
        // 下次打开又冒出来。这一条单独显式置空，代价是一次额外 update。
        if (reqVO.getProjectId() == null) {
            LambdaUpdateWrapper<AftersaleDO> clearProject = new LambdaUpdateWrapper<>();
            clearProject.eq(AftersaleDO::getId, reqVO.getId())
                    .set(AftersaleDO::getProjectId, null);
            ticketMapper.update(null, clearProject);
        }
    }

    /** 删除不限制状态，但已完成/已关单的工单已经生成财务结算凭证，删除会让账实不符 */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteAftersale(Long id) {
        AftersaleDO ticket = validateTicket(id);
        // 与财务口径保持一致：已产生结算凭证的工单不允许物理删除，
        // 否则凭证还在、工单没了，售后和财务两边永远对不上。
        if (Objects.equals(ticket.getStatus(), STATUS_FINISHED)
                || Objects.equals(ticket.getStatus(), STATUS_CLOSED)) {
            throw exception(TICKET_DELETE_FORBIDDEN);
        }
        // 删之前先把这行记进流转日志：整单删掉后，工单号、客户、处理人全都没了，
        // 事后追「这张单谁删的、删的是什么」只能靠日志。先写日志再删，
        // 万一写日志失败还能中止删除（顺序反了就是「数据没了、痕也没了」）。
        writeLog(ticket.getId(), Action.DELETE, ticket.getStatus(), null,
                "删除工单 " + ticket.getTicketNo());
        ticketMapper.deleteById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void assignAftersale(AftersaleActionReqVO reqVO) {
        AftersaleDO ticket = validateTicket(reqVO.getId());
        ensureActionAllowed(ticket, Action.ASSIGN);
        if (reqVO.getAssignUserId() == null) {
            throw exception(ASSIGN_USER_REQUIRED);
        }

        // 条件更新：只有状态仍停在读到的值时才写得进去，双击/并发派单第二次影响 0 行
        int rows = ticketMapper.update(null, new LambdaUpdateWrapper<AftersaleDO>()
                .eq(AftersaleDO::getId, ticket.getId())
                .eq(AftersaleDO::getStatus, ticket.getStatus())
                .set(AftersaleDO::getStatus, STATUS_PENDING_ACCEPT)
                .set(AftersaleDO::getAssignUserId, reqVO.getAssignUserId())
                .set(AftersaleDO::getAssignTime, LocalDateTime.now()));
        if (rows == 0) {
            throw exception(TICKET_STATUS_INVALID, statusLabel(ticket.getStatus()));
        }

        String nickname = getUserNickname(reqVO.getAssignUserId());
        writeLog(ticket.getId(), Action.ASSIGN, ticket.getStatus(), STATUS_PENDING_ACCEPT,
                nickname == null ? "派单" : "派给" + nickname);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void acceptAftersale(Long id) {
        AftersaleDO ticket = validateTicket(id);
        ensureActionAllowed(ticket, Action.ACCEPT);

        // 接单人必须是派单对象：不然 A 派的单可以被 B 抢走，派单就失去意义
        Long loginUserId = SecurityFrameworkUtils.getLoginUserId();
        if (loginUserId == null || !Objects.equals(loginUserId, ticket.getAssignUserId())) {
            throw exception(ACCEPT_NOT_ASSIGNEE);
        }

        int rows = ticketMapper.update(null, new LambdaUpdateWrapper<AftersaleDO>()
                .eq(AftersaleDO::getId, ticket.getId())
                .eq(AftersaleDO::getStatus, ticket.getStatus())
                .set(AftersaleDO::getStatus, STATUS_IN_SERVICE)
                .set(AftersaleDO::getAcceptTime, LocalDateTime.now()));
        if (rows == 0) {
            throw exception(TICKET_STATUS_INVALID, statusLabel(ticket.getStatus()));
        }

        writeLog(ticket.getId(), Action.ACCEPT, ticket.getStatus(), STATUS_IN_SERVICE, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void arriveAftersale(Long id) {
        AftersaleDO ticket = validateTicket(id);
        ensureActionAllowed(ticket, Action.ARRIVE);

        // 状态自己到自己：只回填 arrive_time，方便客户问「师傅几点到的」时有据可查。
        // 仍带原状态条件：并发完工后状态已变，这里影响 0 行而不是覆盖回服务中。
        int rows = ticketMapper.update(null, new LambdaUpdateWrapper<AftersaleDO>()
                .eq(AftersaleDO::getId, ticket.getId())
                .eq(AftersaleDO::getStatus, ticket.getStatus())
                .set(AftersaleDO::getArriveTime, LocalDateTime.now()));
        if (rows == 0) {
            throw exception(TICKET_STATUS_INVALID, statusLabel(ticket.getStatus()));
        }

        writeLog(ticket.getId(), Action.ARRIVE, ticket.getStatus(), STATUS_IN_SERVICE, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void finishAftersale(AftersaleActionReqVO reqVO) {
        AftersaleDO ticket = validateTicket(reqVO.getId());
        ensureActionAllowed(ticket, Action.FINISH);
        // 完工必须由处理人本人操作：别人能把 A 的单点成「已完成」，
        // 工时成本记 0、日志 operator 是 B，A 的单就凭空完成了（完整度审查 Must fix #4）
        assertAssigneeOrAdmin(ticket);
        if (reqVO.getSolutionId() == null) {
            throw exception(FINISH_SOLUTION_REQUIRED);
        }
        AftersaleSolutionDO solution = solutionMapper.selectById(reqVO.getSolutionId());
        if (solution == null) {
            throw exception(TICKET_SOLUTION_NOT_EXISTS);
        }
        BigDecimal cost = reqVO.getCostAmount() == null ? ZERO : reqVO.getCostAmount();
        BigDecimal fee = reqVO.getFeeAmount() == null ? ZERO : reqVO.getFeeAmount();
        if (cost.signum() < 0 || fee.signum() < 0) {
            throw exception(TICKET_AMOUNT_INVALID);
        }

        LocalDateTime finishTime = LocalDateTime.now();
        // 用条件更新「抢占」这张单：只有状态还停在刚才读到的那个值时才写得进去。
        // 双击或 200ms 内重发时，第二次影响 0 行 → 抛状态非法 → 事务回滚，
        // 不会重复写日志、也不会重复往财务落结算凭证（那会让收入凭空多一倍）。
        int rows = ticketMapper.update(null, new LambdaUpdateWrapper<AftersaleDO>()
                .set(AftersaleDO::getStatus, STATUS_FINISHED)
                .set(AftersaleDO::getFinishTime, finishTime)
                .set(AftersaleDO::getSolutionId, solution.getId())
                .set(reqVO.getSolutionDesc() != null, AftersaleDO::getSolutionDesc, reqVO.getSolutionDesc())
                .set(AftersaleDO::getCostAmount, cost)
                .set(AftersaleDO::getFeeAmount, fee)
                // 保修内不收钱：费用为 0 即视为免费，避免客服在「是否免费」和「费用」上填出矛盾
                .set(AftersaleDO::getIsFree, fee.signum() == 0)
                .eq(AftersaleDO::getId, ticket.getId())
                .eq(AftersaleDO::getStatus, ticket.getStatus()));
        if (rows == 0) {
            throw exception(TICKET_STATUS_INVALID, statusLabel(ticket.getStatus()));
        }

        writeLog(ticket.getId(), Action.FINISH, ticket.getStatus(), STATUS_FINISHED, null);

        // 结算进财务：服务费=收入，工时/材料成本=支出。
        // 不落凭证的话，「收 300 成本 120」的单在财务侧完全看不到：实收少 300、支出少 120，
        // 结余虚高 180，流水里也查不到任何来源（完整度审查 Should fix #10）。
        // 时间必须用上面那个 finishTime：ticket 是更新前查出来的快照，finishTime 还是 null，
        // 拿它当账期会被财务侧以「收付款时间不能为空」拒掉（踩过一次）。
        writeSettlementVouchers(ticket, finishTime, fee, cost);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void closeAftersale(Long id) {
        AftersaleDO ticket = validateTicket(id);
        ensureActionAllowed(ticket, Action.CLOSE);
        // 关单同样只有处理人本人能点：关掉之后这单就归档了，
        // 别人替他一关，后续回访责任就断了
        assertAssigneeOrAdmin(ticket);

        int rows = ticketMapper.update(null, new LambdaUpdateWrapper<AftersaleDO>()
                .eq(AftersaleDO::getId, ticket.getId())
                .eq(AftersaleDO::getStatus, ticket.getStatus())
                .set(AftersaleDO::getStatus, STATUS_CLOSED)
                .set(AftersaleDO::getCloseTime, LocalDateTime.now()));
        if (rows == 0) {
            throw exception(TICKET_STATUS_INVALID, statusLabel(ticket.getStatus()));
        }

        writeLog(ticket.getId(), Action.CLOSE, ticket.getStatus(), STATUS_CLOSED, null);
    }

    /**
     * 退回：2/3 → 1，并清空处理人
     *
     * 必须用 UpdateWrapper 显式 set null：MyBatis-Plus 的 updateById 默认忽略 null 字段，
     * 用 updateById 写 status=1 会把 assign_user_id 留在库里，下一轮派单就出现「新师傅还没接单，
     * 老师傅还能接」的错乱。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void rejectAftersale(AftersaleActionReqVO reqVO) {
        AftersaleDO ticket = validateTicket(reqVO.getId());
        ensureActionAllowed(ticket, Action.REJECT);
        // 退回会把单打回「待派单」并清空处理人：不校验的话 B 能把 A 手上的单
        // 直接打回公池（等于绕过派单抢单），A 的接单记录也就断了
        assertAssigneeOrAdmin(ticket);

        LocalDateTime now = LocalDateTime.now();
        LambdaUpdateWrapper<AftersaleDO> wrapper = new LambdaUpdateWrapper<>();
        // 不要手写 .eq(getDeleted, false)：deleted 在 PG 里是 smallint，
        // 拿 Boolean 去比会报 operator does not exist: smallint = boolean（踩过，退回 500）。
        // MP 的 @TableLogic 会自动补 deleted = 0，这里不需要也不该写。
        wrapper.eq(AftersaleDO::getId, ticket.getId())
                .eq(AftersaleDO::getStatus, ticket.getStatus())
                .set(AftersaleDO::getStatus, STATUS_PENDING_ASSIGN)
                .set(AftersaleDO::getAssignUserId, null)
                .set(AftersaleDO::getAssignTime, null)
                .set(AftersaleDO::getUpdateTime, now);
        Long loginUserId = SecurityFrameworkUtils.getLoginUserId();
        if (loginUserId != null) {
            wrapper.set(AftersaleDO::getUpdater, String.valueOf(loginUserId));
        }
        int rows = ticketMapper.update(null, wrapper);
        if (rows == 0) {
            throw exception(TICKET_STATUS_INVALID, statusLabel(ticket.getStatus()));
        }

        writeLog(ticket.getId(), Action.REJECT, ticket.getStatus(), STATUS_PENDING_ASSIGN, reqVO.getRemark());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelAftersale(AftersaleActionReqVO reqVO) {
        AftersaleDO ticket = validateTicket(reqVO.getId());
        ensureActionAllowed(ticket, Action.CANCEL);
        // 取消**不校验**处理人，是有意的：取消的发起方经常不是技师 ——
        // 客户打电话说「不修了」，接电话的客服要能替客户取消，而这时工单可能还在
        // 某人手上（待接收 / 待派单）。按处理人硬拦会让客服只能去找技师本人操作。
        // 代价是技师也能取消自己手上的单，但状态机只允许 1/2 两个状态取消，
        // 且在客户侧没有账号体系的现阶段，客服代取消是更刚性的需求。

        int rows = ticketMapper.update(null, new LambdaUpdateWrapper<AftersaleDO>()
                .eq(AftersaleDO::getId, ticket.getId())
                .eq(AftersaleDO::getStatus, ticket.getStatus())
                .set(AftersaleDO::getStatus, STATUS_CANCELLED));
        if (rows == 0) {
            throw exception(TICKET_STATUS_INVALID, statusLabel(ticket.getStatus()));
        }

        writeLog(ticket.getId(), Action.CANCEL, ticket.getStatus(), STATUS_CANCELLED, reqVO.getRemark());
    }

    // ==================== 读 ====================

    @Override
    public AftersaleRespVO getAftersale(Long id) {
        // 越权与不存在统一返回 404（TICKET_NOT_EXISTS），避免通过 id 探测别家工单
        AftersaleDO ticket = validateTicket(id);
        AftersaleRespVO vo = BeanUtils.toBean(ticket, AftersaleRespVO.class);
        fillNames(List.of(ticket), List.of(vo));
        return vo;
    }

    @Override
    public PageResult<AftersaleRespVO> getAftersalePage(AftersalePageReqVO reqVO) {
        PageResult<AftersaleDO> page = ticketMapper.selectPage(reqVO);
        PageResult<AftersaleRespVO> result = BeanUtils.toBean(page, AftersaleRespVO.class);
        fillNames(page.getList(), result.getList());
        return result;
    }

    @Override
    public List<AftersaleLogRespVO> getLogList(Long ticketId) {
        List<AftersaleLogDO> logs = logMapper.selectListByTicketId(ticketId);
        List<AftersaleLogRespVO> result = BeanUtils.toBean(logs, AftersaleLogRespVO.class);

        Set<Long> userIds = logs.stream().map(AftersaleLogDO::getOperatorId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, AdminUserRespDTO> userMap = getUserMap(userIds);
        for (int i = 0; i < logs.size(); i++) {
            Long operatorId = logs.get(i).getOperatorId();
            AdminUserRespDTO user = operatorId == null ? null : userMap.get(operatorId);
            if (user != null) {
                result.get(i).setOperatorName(user.getNickname());
            }
        }
        return result;
    }

    @Override
    public AftersaleStatRespVO getStat() {
        // 统计与列表同口径：不传部门时只看当前用户部门范围
        Long scopeDeptId = DeptScopeUtils.resolveScopeDeptId(null);
        List<AftersaleDO> tickets = ticketMapper.selectListForStatistics(scopeDeptId);
        Map<Integer, Long> countMap = new HashMap<>();
        for (AftersaleDO ticket : tickets) {
            countMap.merge(ticket.getStatus() == null ? STATUS_PENDING_ASSIGN : ticket.getStatus(), 1L, Long::sum);
        }

        AftersaleStatRespVO stat = new AftersaleStatRespVO();
        stat.setPending(countMap.getOrDefault(STATUS_PENDING_ASSIGN, 0L));
        stat.setAccepted(countMap.getOrDefault(STATUS_PENDING_ACCEPT, 0L));
        stat.setInService(countMap.getOrDefault(STATUS_IN_SERVICE, 0L));
        stat.setFinished(countMap.getOrDefault(STATUS_FINISHED, 0L));
        stat.setTotal((long) tickets.size());
        stat.setTodayNew(ticketMapper.selectCountCreatedAfter(LocalDate.now().atStartOfDay(), scopeDeptId));
        return stat;
    }

    // ==================== 状态机 ====================

    /** 状态机能走这一步吗；不能则抛「当前状态 + 该做什么」的具体错误 */
    private void ensureActionAllowed(AftersaleDO ticket, Action action) {
        if (ticket.getStatus() == null) {
            // 库列是 NOT NULL，走到这里说明数据被人工改坏了；不要让它变成 NPE
            throw exception(TICKET_STATUS_INVALID, "空");
        }
        Set<Action> allowed = ALLOWED_ACTIONS.getOrDefault(ticket.getStatus(), Set.of());
        if (!allowed.contains(action)) {
            throw exception(action.errorCode, statusLabel(ticket.getStatus()));
        }
    }

    /**
     * 工单动作
     *
     * 枚举只带「状态不允许时用哪个错误码」。目标状态与字段回填放在各自的 Service 方法里，
     * 因为「完成」要写 5 个字段、「派单」要写 2 个，塞进枚举反而更难读；
     * 日志里的 to_status 也直接写常量，和 Map 里的状态一一对应，肉眼可核对。
     */
    private enum Action {
        CREATE(TICKET_STATUS_INVALID),
        ASSIGN(ASSIGN_FORBIDDEN),
        ACCEPT(ACCEPT_FORBIDDEN),
        ARRIVE(ARRIVE_FORBIDDEN),
        FINISH(FINISH_FORBIDDEN),
        CLOSE(CLOSE_FORBIDDEN),
        REJECT(REJECT_FORBIDDEN),
        CANCEL(CANCEL_FORBIDDEN),
        /**
         * 整单删除：**只用于写流转日志，不参与状态机**
         *
         * 删除不限制状态，所以也不需要「当前状态允不允许」的判断，errorCode 给兜底值即可
         * （和 CREATE 一样）。日志里的 action 会落成 "delete"，前端没有对应标签时原样显示。
         */
        DELETE(TICKET_STATUS_INVALID);

        /** 状态不允许时的错误码；CREATE 不会被状态机校验用到，给个兜底值即可 */
        private final ErrorCode errorCode;

        Action(ErrorCode errorCode) {
            this.errorCode = errorCode;
        }
    }

    // ==================== 私有方法 ====================

    private AftersaleDO validateTicket(Long id) {
        AftersaleDO ticket = id == null ? null : ticketMapper.selectById(id);
        if (ticket == null) {
            throw exception(TICKET_NOT_EXISTS);
        }
        // 改/删/派单/接单/完成/关单/取消全部走这里：越权同样按不存在处理
        if (!inDeptScope(ticket.getDeptId())) {
            throw exception(TICKET_NOT_EXISTS);
        }
        return ticket;
    }

    /** 当前登录人是否有权操作该部门的数据（超管放行；未挂部门按 DeptScopeUtils 规则处理） */
    private boolean inDeptScope(Long deptId) {
        try {
            DeptScopeUtils.assertSameDept(deptId);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /** 新建/改单时校验客户所属部门；越权按客户不存在返回，避免泄露别家客户 */
    private void assertCustomerInScope(CustomerDO customer) {
        if (customer.getDeptId() != null && !inDeptScope(customer.getDeptId())) {
            throw exception(TICKET_CUSTOMER_NOT_EXISTS);
        }
    }

    /** 工单归属部门：优先客户部门，其次登录人部门，都没有落 0（与其它域一致） */
    private Long resolveTicketDeptId(CustomerDO customer) {
        if (customer.getDeptId() != null) {
            return customer.getDeptId();
        }
        Long loginDeptId = SecurityFrameworkUtils.getLoginUserDeptId();
        if (loginDeptId != null) {
            return loginDeptId;
        }
        log.warn("[resolveTicketDeptId][客户与登录人都未挂部门，工单归属记为 0] customerId={}",
                customer.getId());
        return 0L;
    }

    /**
     * 只有这张单的处理人本人（或超管）能推进它
     *
     * 修的是完整度审查 Must fix #4：原来只有「接单」校验了处理人，完工/关单/退回谁点都行。
     * 技师 B 调 finish 把 A 的单点成已完成 → 工时成本记 0、日志 operator 是 B，
     * A 的单凭空完成；B 调 reject 还能把 A 手上的单打回待派单（等于绕过派单抢单）。
     *
     * 两个放行分支都要说清：
     *   - 超管放行：管理员纠错/收尾的正当入口，没有它线上出问题没人能救；
     *   - assignUserId 为空放行：理论上到不了（状态机要求先派单再接收），
     *     但历史脏数据里确实可能有「服务中但没有处理人」的单，硬拦会让它彻底卡死。
     */
    private void assertAssigneeOrAdmin(AftersaleDO ticket) {
        if (DeptScopeUtils.isSuperAdmin()) {
            return;
        }
        Long me = DeptScopeUtils.currentUserId();
        if (ticket.getAssignUserId() != null && !ticket.getAssignUserId().equals(me)) {
            throw exception(AFTERSALE_NOT_ASSIGNEE);
        }
    }

    /**
     * 完工结算落财务凭证：服务费记收入、成本记支出
     *
     * 三条刻意的设计：
     *  1) 每张凭证用独立事务（REQUIRES_NEW）：工单状态已经流转、技师已经完工，
     *     财务侧写库失败绝不能把工单回滚 —— 现场事实已经发生了，回滚只会让数据和现实相反。
     *  2) 失败只记 log.error + 补一条流转日志「待补录」，不抛异常。这条日志就是补偿入口：
     *     财务按它手工补录（没有为此加独立字段，避免为了一次补偿改表结构）。
     *  3) 归属店取「客户的门店」，不是登录人的门店：店长跨店帮人收尾时，钱必须归到接单的那个店。
     *     注意 crm_aftersale 表本身没有 dept_id（工单是跟着客户走的），所以只能从客户取。
     * 【何时必须改】当出现「费用归属 ≠ 客户门店」的需求时（如跨店派单、总部统一结算、
     *   连锁客户按安装地址归集），必须给 crm_aftersale 加 dept_id 列，不能再拿客户门店顶 ——
     *   那会让「同一客户的两个门店订单」合并到一处，两边都算不清。
     *
     * 未联动：工单被删除时不会生成反向凭证 —— 售后没有「冲正」动作，删除也不校验财务状态。
     * 真需要冲正时按备注里的工单号在财务里手工反向登记（查得到来源）。
     */
    private void writeSettlementVouchers(AftersaleDO ticket, LocalDateTime payTime,
                                        BigDecimal fee, BigDecimal cost) {
        if (!isPositive(fee) && !isPositive(cost)) {
            return;   // 免费单：一张凭证都不用落，也省掉查客户
        }
        Long deptId = resolveDeptId(ticket);
        createVoucherQuietly(ticket, deptId, payTime, fee, VOUCHER_BIZ_INCOME, VOUCHER_INCOME_TYPE, "服务费");
        createVoucherQuietly(ticket, deptId, payTime, cost, VOUCHER_BIZ_EXPENSE, VOUCHER_EXPENSE_TYPE, "成本");
    }

    private static boolean isPositive(BigDecimal value) {
        return value != null && value.signum() > 0;
    }

    /**
     * 工单费用归属的门店 = 客户的门店
     *
     * 工单表没有 dept_id（见 writeSettlementVouchers 的说明），客户被删除时返回 null，
     * 由 createVoucherQuietly 记一条「待补录」日志，而不是把钱随便记到某个店上。
     */
    private Long resolveDeptId(AftersaleDO ticket) {
        // 工单已自带 dept_id（创建时按客户部门回填），优先用它；
        // 历史数据 dept_id 为空时才回查客户，避免老工单结算时找不到门店。
        if (ticket.getDeptId() != null) {
            return ticket.getDeptId();
        }
        CustomerDO customer = ticket.getCustomerId() == null ? null
                : customerMapper.selectById(ticket.getCustomerId());
        return customer == null ? null : customer.getDeptId();
    }

    /**
     * 安静地创建一张凭证：金额/门店不合法就跳过，任何异常都只记录不抛出
     *
     * 金额为 0 不落凭证：保修内免费单写一张 0 元凭证，等于往财务表里塞噪音，
     * 统计口径也要为它写特例。
     */
    private void createVoucherQuietly(AftersaleDO ticket, Long deptId, LocalDateTime payTime,
                                      BigDecimal amount, int bizType, String type, String label) {
        if (amount == null || amount.signum() <= 0) {
            return;
        }
        // 凭证金额要求最多两位小数；四舍五入后为 0 的（如 0.004）同样跳过
        BigDecimal normalized = amount.setScale(2, RoundingMode.HALF_UP);
        if (normalized.signum() <= 0) {
            return;
        }
        if (deptId == null) {
            log.error("[finishAftersale][工单 {} 找不到归属门店，{}凭证未生成，需手工补录] amount={}",
                    ticket.getTicketNo(), label, normalized);
            writeLog(ticket.getId(), Action.FINISH, STATUS_FINISHED, STATUS_FINISHED,
                    "财务凭证未生成（" + label + " " + normalized + "）：客户已删除，找不到归属门店，待补录");
            return;
        }
        try {
            TransactionTemplate requiresNew = new TransactionTemplate(transactionManager);
            requiresNew.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            requiresNew.executeWithoutResult(status -> {
                VoucherSaveReqVO reqVO = new VoucherSaveReqVO();
                reqVO.setDeptId(deptId);
                reqVO.setBizType(bizType);
                reqVO.setAmount(normalized);
                // 收支类别跟 bizType 联动，只填对应的那一个（财务侧对两者都有非空校验）
                reqVO.setIncomeType(bizType == VOUCHER_BIZ_INCOME ? type : null);
                reqVO.setExpenseType(bizType == VOUCHER_BIZ_EXPENSE ? type : null);
                reqVO.setProjectId(ticket.getProjectId());
                reqVO.setCustomerId(ticket.getCustomerId());
                // 账期按完工时间归集，跟工单时间对得上；用 now() 会在跨月收尾时归错月份
                reqVO.setPayTime(payTime);
                reqVO.setRemark("售后工单 " + ticket.getTicketNo() + " " + label);
                voucherService.createVoucher(reqVO);
            });
        } catch (Exception e) {
            // 财务侧的失败（账期已归档、类别不合法、连接抖动）都不能影响工单完工
            log.error("[finishAftersale][工单 {} 的{}凭证生成失败，需手工补录] bizType={} amount={}",
                    ticket.getTicketNo(), label, bizType, normalized, e);
            writeLog(ticket.getId(), Action.FINISH, STATUS_FINISHED, STATUS_FINISHED,
                    "财务凭证生成失败（" + label + " " + normalized + "），待补录：" + e.getMessage());
        }
    }

    private CustomerDO validateCustomer(Long customerId) {
        CustomerDO customer = customerId == null ? null : customerMapper.selectById(customerId);
        if (customer == null) {
            throw exception(TICKET_CUSTOMER_NOT_EXISTS);
        }
        return customer;
    }

    private AftersaleTypeDO validateType(Long typeId) {
        AftersaleTypeDO type = typeId == null ? null : typeMapper.selectById(typeId);
        if (type == null) {
            throw exception(TICKET_TYPE_NOT_EXISTS);
        }
        if (Integer.valueOf(1).equals(type.getStatus())) {
            throw exception(TICKET_TYPE_DISABLED, type.getName());
        }
        return type;
    }

    private void validateUrgency(Integer urgency) {
        if (urgency != null && urgency != URGENCY_NORMAL && urgency != URGENCY_URGENT) {
            throw exception(TICKET_URGENCY_INVALID);
        }
    }

    /** 联系人/电话/地址留空时取客户的，省掉客服重复录入 */
    private void fillContactFromCustomer(AftersaleDO ticket, CustomerDO customer) {
        if (!StringUtils.hasText(ticket.getContactName())) {
            ticket.setContactName(customer.getName());
        }
        if (!StringUtils.hasText(ticket.getContactPhone())) {
            ticket.setContactPhone(customer.getPhone());
        }
        if (!StringUtils.hasText(ticket.getAddress())) {
            ticket.setAddress(customer.getAddress());
        }
    }

    /**
     * 工单号：AS + yyyyMMdd + 4 位当日序号
     *
     * 必须在本事务内调用（带 FOR UPDATE），且外层要能接住唯一索引冲突后重试，
     * 否则两个并发创建会拿到同一个号。
     */
    private String nextTicketNo() {
        String prefix = TICKET_NO_PREFIX + LocalDate.now().format(DATE_FMT);
        AftersaleDO last = ticketMapper.selectLastByTicketNoPrefix(prefix);
        int seq = 1;
        if (last != null && last.getTicketNo() != null && last.getTicketNo().length() > prefix.length()) {
            try {
                seq = Integer.parseInt(last.getTicketNo().substring(prefix.length())) + 1;
            } catch (NumberFormatException e) {
                log.warn("[nextTicketNo][单号后缀非数字，重置序号] ticketNo={}", last.getTicketNo());
            }
        }
        if (seq > 9999) {
            // 4 位序号用完了。与其生成 5 位破坏格式，不如让管理员知道当天量已经超出设计
            log.error("[nextTicketNo][当日工单号已用尽] prefix={}", prefix);
            throw exception(TICKET_NO_CONFLICT);
        }
        return prefix + String.format("%04d", seq);
    }

    /** 写流转日志；remark 截断到 255，避免用户填的长原因把整条流转写失败 */
    private void writeLog(Long ticketId, Action action, Integer fromStatus, Integer toStatus, String remark) {
        AftersaleLogDO logDO = new AftersaleLogDO();
        logDO.setTicketId(ticketId);
        logDO.setAction(action.name().toLowerCase());
        logDO.setFromStatus(fromStatus);
        logDO.setToStatus(toStatus);
        logDO.setOperatorId(SecurityFrameworkUtils.getLoginUserId());
        logDO.setRemark(truncate(remark, 255));
        logDO.setCreateTime(LocalDateTime.now());
        logMapper.insert(logDO);
    }

    /** 列表/详情的联表字段：一次 IN 查完，不在循环里逐条查 */
    private void fillNames(List<AftersaleDO> tickets, List<AftersaleRespVO> vos) {
        if (tickets.isEmpty() || vos.isEmpty()) {
            return;
        }
        Set<Long> customerIds = tickets.stream().map(AftersaleDO::getCustomerId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        // 含已删客户：历史工单不能因为客户被删就显示成空白（师傅/客服回看时认不出人）
        Map<Long, CustomerDO> customerMap = customerIds.isEmpty() ? Collections.emptyMap()
                : customerMapper.selectByIdsIncludeDeleted(customerIds).stream()
                        .collect(Collectors.toMap(CustomerDO::getId, Function.identity(), (a, b) -> a));

        Set<Long> typeIds = tickets.stream().map(AftersaleDO::getTypeId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, AftersaleTypeDO> typeMap = typeIds.isEmpty() ? Collections.emptyMap()
                : typeMapper.selectByIds(typeIds).stream()
                        .collect(Collectors.toMap(AftersaleTypeDO::getId, Function.identity(), (a, b) -> a));

        Set<Long> solutionIds = tickets.stream().map(AftersaleDO::getSolutionId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, AftersaleSolutionDO> solutionMap = solutionIds.isEmpty() ? Collections.emptyMap()
                : solutionMapper.selectByIds(solutionIds).stream()
                        .collect(Collectors.toMap(AftersaleSolutionDO::getId, Function.identity(), (a, b) -> a));

        Set<Long> userIds = tickets.stream().map(AftersaleDO::getAssignUserId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, AdminUserRespDTO> userMap = getUserMap(userIds);

        for (int i = 0; i < tickets.size(); i++) {
            AftersaleDO ticket = tickets.get(i);
            AftersaleRespVO vo = vos.get(i);
            vo.setImages(fromJsonArray(ticket.getImagesJson()));

            CustomerDO customer = ticket.getCustomerId() == null ? null : customerMap.get(ticket.getCustomerId());
            if (customer != null) {
                vo.setCustomerName(customer.getName());
                // 已删客户照样显示名字，但打个标记让前端提示「已删除」
                vo.setCustomerDeleted(Boolean.TRUE.equals(customer.getDeleted()));
            }
            AftersaleTypeDO type = ticket.getTypeId() == null ? null : typeMap.get(ticket.getTypeId());
            if (type != null) {
                vo.setTypeName(type.getName());
            }
            AftersaleSolutionDO solution = ticket.getSolutionId() == null ? null
                    : solutionMap.get(ticket.getSolutionId());
            if (solution != null) {
                vo.setSolutionName(solution.getName());
            }
            AdminUserRespDTO user = ticket.getAssignUserId() == null ? null
                    : userMap.get(ticket.getAssignUserId());
            if (user != null) {
                vo.setAssignUserName(user.getNickname());
            }
        }
    }

    private Map<Long, AdminUserRespDTO> getUserMap(Set<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return adminUserApi.getUserMap(userIds);
    }

    private String getUserNickname(Long userId) {
        if (userId == null) {
            return null;
        }
        AdminUserRespDTO user = getUserMap(Collections.singleton(userId)).get(userId);
        return user == null ? null : user.getNickname();
    }

    private String toJsonArray(List<String> images) {
        if (images == null || images.isEmpty()) {
            return "[]";
        }
        return JsonUtils.toJsonString(images);
    }

    private List<String> fromJsonArray(String json) {
        if (!StringUtils.hasText(json)) {
            return new ArrayList<>();
        }
        try {
            List<String> list = JsonUtils.parseArray(json, String.class);
            return list == null ? new ArrayList<>() : list;
        } catch (Exception e) {
            log.warn("[fromJsonArray][图片字段不是合法 JSON 数组] json={}", json);
            return new ArrayList<>();
        }
    }

    /** 状态文案：跨模块聚合（客户全景等）复用同一份映射，避免两处各写一份状态名 */
    public static String statusLabel(Integer status) {
        if (status == null) {
            return "未知";
        }
        return STATUS_LABELS.getOrDefault(status, "未知(" + status + ")");
    }

    private String truncate(String text, int maxLength) {
        if (text == null) {
            return null;
        }
        return text.length() <= maxLength ? text : text.substring(0, maxLength);
    }

}
