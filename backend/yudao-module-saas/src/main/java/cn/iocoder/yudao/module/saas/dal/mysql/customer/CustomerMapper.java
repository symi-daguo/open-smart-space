/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.customer;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerPoolPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerDO;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * 客户 Mapper
 *
 * 注意：所有查询条件都下推到 SQL，不在应用层过滤。
 * tenant_id 由 TenantDatabaseInterceptor 自动追加，这里不写。
 */
@Mapper
public interface CustomerMapper extends BaseMapperX<CustomerDO> {

    /** 公海：2 */
    Integer POOL_STATUS_PUBLIC = 2;

    /**
     * 按 id 批量查客户，**包含已逻辑删除的**
     *
     * 为什么需要：历史工单不能因为客户被删就变成「无主」——售后回看时至少要能看到当初是哪个客户。
     * 原生 @Select 不会像 MP 内置方法那样自动追加 deleted = 0，正好用来查已删行；
     * 租户过滤仍然生效（CustomerDO 继承 TenantBaseDO，拦截器照样补 tenant_id）。
     *
     * 只用于「展示历史」的场景（如工单里的客户名），不要拿它做业务校验。
     */
    @Select("<script>SELECT * FROM crm_customer WHERE id IN "
            + "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>"
            + "</script>")
    List<CustomerDO> selectByIdsIncludeDeleted(@Param("ids") java.util.Collection<Long> ids);

    default PageResult<CustomerDO> selectPage(CustomerPageReqVO reqVO) {
        LambdaQueryWrapperX<CustomerDO> wrapper = new LambdaQueryWrapperX<CustomerDO>();
        // name 关键字同时匹配联系人姓名与公司名（方案新建弹窗输公司名也要能查到）；
        // 包成独立 AND 块，否则 OR 会把后面 phone / status / 部门范围等条件一起短路掉。
        wrapper.and(StringUtils.hasText(reqVO.getName()), w -> w.like(CustomerDO::getName, reqVO.getName())
                .or().like(CustomerDO::getCompanyName, reqVO.getName()));
        wrapper.likeIfPresent(CustomerDO::getPhone, reqVO.getPhone());
        wrapper.likeIfPresent(CustomerDO::getProjectName, reqVO.getProjectName());
        wrapper.eqIfPresent(CustomerDO::getStatus, reqVO.getStatus());
        wrapper.eqIfPresent(CustomerDO::getOwnerId, reqVO.getOwnerId());
        wrapper.eqIfPresent(CustomerDO::getPoolStatus, reqVO.getPoolStatus());
        wrapper.geIfPresent(CustomerDO::getNextFollowTime, reqVO.getFollowTimeBegin());
        wrapper.leIfPresent(CustomerDO::getNextFollowTime, reqVO.getFollowTimeEnd());
        // 「搜索字段」配置页开出来的筛选维度（crm_search_field.fieldKey 与这些字段同名）。
        // 每条都是 ifPresent 语义：业务员没填的维度不参与 SQL，不会把结果集意外收窄成空。
        // 面积用区间：客户填的是「100 ㎡左右」这种量级判断，精确等值没人用得上。
        wrapper.eqIfPresent(CustomerDO::getLevel, reqVO.getLevel());
        wrapper.eqIfPresent(CustomerDO::getChannelId, reqVO.getChannelId());
        wrapper.eqIfPresent(CustomerDO::getHouseType, reqVO.getHouseType());
        wrapper.eqIfPresent(CustomerDO::getStage, reqVO.getStage());
        wrapper.geIfPresent(CustomerDO::getAreaSize, reqVO.getAreaMin());
        wrapper.leIfPresent(CustomerDO::getAreaSize, reqVO.getAreaMax());
        // 部门条件不写 eqIfPresent：组织树落地后范围是「本部门 + 所有下级」，
        // 单个 eq 只能看到本级。展开逻辑统一在 DeptScopeUtils，超管也按子树展开。
        // v1.1.2：SELF 范围按 owner_id 仅本人；DEPT_SUB / ALL 口径不变。
        DeptScopeUtils.applyScope(wrapper, CustomerDO::getDeptId, CustomerDO::getOwnerId, reqVO.getDeptId());
        wrapper.orderByDesc(CustomerDO::getId);
        return selectPage(reqVO, wrapper);
    }

    /**
     * 客户池（公海）分页
     *
     * 排序用 create_time 而不是 id：公海是按「这个线索放了多久」被捞的，
     * 越久没人要的越该优先分出去；雪花 id 虽然近似时间序，但跨节点不保证单调。
     */
    default PageResult<CustomerDO> selectPoolPage(CustomerPoolPageReqVO reqVO) {
        LambdaQueryWrapperX<CustomerDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.eq(CustomerDO::getPoolStatus, POOL_STATUS_PUBLIC);
        DeptScopeUtils.applyDeptScope(wrapper, CustomerDO::getDeptId, reqVO.getDeptId());
        wrapper.eqIfPresent(CustomerDO::getRegionCode, reqVO.getRegionCode());
        String keyword = reqVO.getKeyword();
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            wrapper.and(w -> w.like(CustomerDO::getName, kw)
                    .or().like(CustomerDO::getCompanyName, kw)
                    .or().like(CustomerDO::getPhone, kw)
                    .or().like(CustomerDO::getCustomerNo, kw)
                    .or().like(CustomerDO::getProjectName, kw));
        }
        wrapper.orderByDesc(CustomerDO::getCreateTime);
        return selectPage(reqVO, wrapper);
    }

    /** 按客户编号查（同样避开 selectOne 的 cursor 路径，原因见 ProductMapper.selectByBarcode） */
    default CustomerDO selectByCustomerNo(String customerNo) {
        List<CustomerDO> list = selectList(new LambdaQueryWrapperX<CustomerDO>()
                .eq(CustomerDO::getCustomerNo, customerNo)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    default Long selectCountByDeptId(Long deptId) {
        return selectCount(CustomerDO::getDeptId, deptId);
    }

    // ==================== 客户池统计 / 离职转移 ====================

    /** 按客户池状态计数（1 私海 2 公海） */
    default Long selectCountByPoolStatus(Integer poolStatus) {
        return selectCount(new LambdaQueryWrapperX<CustomerDO>()
                .eq(CustomerDO::getPoolStatus, poolStatus));
    }

    /** 某业务员名下客户数 */
    default Long selectCountByOwnerId(Long ownerId) {
        return selectCount(CustomerDO::getOwnerId, ownerId);
    }

    /** 某时间点之后创建、且仍在公海的客户数（「今日新增未分配」） */
    default Long selectCountPoolCreatedAfter(LocalDateTime beginTime) {
        return selectCount(new LambdaQueryWrapperX<CustomerDO>()
                .eq(CustomerDO::getPoolStatus, POOL_STATUS_PUBLIC)
                .ge(CustomerDO::getCreateTime, beginTime));
    }

    /**
     * 某业务员名下的全部客户（离职转移用）
     *
     * 不返回公海客户：公海客户本来就没有归属人，不该被「带走」。
     */
    default List<CustomerDO> selectListByOwnerId(Long ownerId) {
        return selectList(new LambdaQueryWrapperX<CustomerDO>()
                .eq(CustomerDO::getOwnerId, ownerId)
                .orderByAsc(CustomerDO::getId));
    }

    // ==================== 客户批量导入 ====================

    /**
     * 当前租户的全部部门（id + name），供导入时按「所属门店」名称反查 deptId
     *
     * 为什么不写 tenant_id 条件：TenantLineInnerInterceptor 会给所有 SQL
     * （含原生 @Select）自动补 tenant_id，手写反而变成 `tenant_id = 1 AND tenant_id = 1`
     * （同 DashboardMapper 类注释里踩过的坑）。
     * 原生 SQL 必须手写 deleted = 0：@TableLogic 只对 Wrapper 生效，对 @Select 不生效。
     */
    @Select("SELECT id, name FROM system_dept WHERE deleted = 0 ORDER BY id")
    List<Map<String, Object>> selectDeptIdNameList();

    /**
     * 租户里已存在这些手机号的记录（只取 phone 一列）
     *
     * 导入判重用：逐行 selectCount 是 8000 次查询，这里按 500 一批 IN 查完。
     * 只能当「提前告知」用，真正的唯一性仍由 uk_crm_customer_phone 保证
     * （两个人同时导入同一份文件时，预检那一瞬间两边都查不到）。
     */
    default List<String> selectExistingPhones(Collection<String> phones) {
        if (phones == null || phones.isEmpty()) {
            return Collections.emptyList();
        }
        List<CustomerDO> list = selectList(new QueryWrapper<CustomerDO>()
                .select("phone")
                .in("phone", phones));
        List<String> result = new ArrayList<>(list.size());
        for (CustomerDO customer : list) {
            if (customer.getPhone() != null) {
                result.add(customer.getPhone());
            }
        }
        return result;
    }

    // ==================== 跟进 / 丢单统计 ====================

    /**
     * 丢单原因分组统计：只数 status=4 且未删除的客户。
     * 空字符串 / NULL 原因统一归到 other，前端按编码显示中文标签。
     * 原生 @Select 必须手写 deleted = 0；tenant_id 仍由租户拦截器自动追加。
     */
    @Select("SELECT COALESCE(NULLIF(lost_reason, ''), 'other') AS reason, COUNT(*) AS count "
            + "FROM crm_customer WHERE deleted = 0 AND status = 4 "
            + "GROUP BY COALESCE(NULLIF(lost_reason, ''), 'other') "
            + "ORDER BY count DESC, reason ASC")
    List<Map<String, Object>> selectLostReasonStat();

    /**
     * 超期未跟进客户：next_follow_time < now 且 status≠4（流失客户不再催跟进）。
     * 数据范围按当前账号收束（部门子树 / 仅本人），按下次跟进时间升序。
     */
    default List<CustomerDO> selectOverdueFollowList(LocalDateTime now, int limit) {
        LambdaQueryWrapperX<CustomerDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.isNotNull(CustomerDO::getNextFollowTime);
        wrapper.lt(CustomerDO::getNextFollowTime, now);
        wrapper.ne(CustomerDO::getStatus, 4);
        wrapper.orderByAsc(CustomerDO::getNextFollowTime);
        DeptScopeUtils.applyScope(wrapper, CustomerDO::getDeptId, CustomerDO::getOwnerId, null);
        wrapper.last("LIMIT " + limit);
        return selectList(wrapper);
    }

    /** 超期未跟进客户计数（提醒扫描用，口径同 selectOverdueFollowList，按当前账号数据范围收束） */
    default Long selectCountOverdueFollow(LocalDateTime now) {
        LambdaQueryWrapperX<CustomerDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.isNotNull(CustomerDO::getNextFollowTime);
        wrapper.lt(CustomerDO::getNextFollowTime, now);
        wrapper.ne(CustomerDO::getStatus, 4);
        DeptScopeUtils.applyScope(wrapper, CustomerDO::getDeptId, CustomerDO::getOwnerId, null);
        return selectCount(wrapper);
    }
}
