/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.contract;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.EleContractPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.contract.EleContractDO;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.apache.ibatis.annotations.Mapper;
import org.springframework.util.StringUtils;

import java.util.List;

@Mapper
public interface EleContractMapper extends BaseMapperX<EleContractDO> {

    default PageResult<EleContractDO> selectPage(EleContractPageReqVO reqVO) {
        LambdaQueryWrapperX<EleContractDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.eqIfPresent(EleContractDO::getStatus, reqVO.getStatus())
                .eqIfPresent(EleContractDO::getTemplateId, reqVO.getTemplateId())
                .eqIfPresent(EleContractDO::getCustomerId, reqVO.getCustomerId())
                .eqIfPresent(EleContractDO::getProjectId, reqVO.getProjectId())
                .betweenIfPresent(EleContractDO::getCreateTime, reqVO.getCreateTime());
        // 关键字同时打单号与标题：现场报的是「那份 HT2026…」，老板记的是「XX 项目合同」
        if (StringUtils.hasText(reqVO.getKeyword())) {
            String keyword = reqVO.getKeyword().trim();
            wrapper.and(w -> w.like(EleContractDO::getContractNo, keyword)
                    .or().like(EleContractDO::getTitle, keyword));
        }
        // 部门收束：不传 deptId 不等于不限，而是限定到本部门 + 所有下级（见 DeptScopeUtils 类注释）
        DeptScopeUtils.applyDeptScope(wrapper, EleContractDO::getDeptId, reqVO.getDeptId());
        wrapper.orderByDesc(EleContractDO::getId);
        return selectPage(reqVO, wrapper);
    }

    /**
     * 按合同编号查（验真入口；也用于生成单号前的撞号检查）
     *
     * 租户拦截器会自动补 tenant_id，所以这里不手写 —— 手写会和拦截器拼出
     * 两个 tenant_id 条件（不报错，但白跑一次索引）。
     */
    default EleContractDO selectByContractNo(String contractNo) {
        return selectLastOne(new LambdaQueryWrapperX<EleContractDO>()
                .eq(EleContractDO::getContractNo, contractNo));
    }

    /** 按文件哈希查（验真入口：当事人手里只有一枚 hash 的情况） */
    default EleContractDO selectByContentHash(String contentHash) {
        return selectLastOne(new LambdaQueryWrapperX<EleContractDO>()
                .eq(EleContractDO::getContentHash, contentHash));
    }

    /**
     * 按项目查「当前有效」的合同（凭证回填 contract_id 用）
     *
     * 同一项目可能先后签过多份，取最新一份且排除已作废（status = 4）；
     * 售后/Agent 建凭证只带 projectId，没有它合同「已收」永远归集不到。
     */
    default EleContractDO selectLatestByProjectId(Long projectId) {
        List<EleContractDO> list = selectList(new LambdaQueryWrapperX<EleContractDO>()
                .eq(EleContractDO::getProjectId, projectId)
                .ne(EleContractDO::getStatus, 4)
                .orderByDesc(EleContractDO::getId)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    /**
     * 取当天已用的最大合同编号（生成下一个序号）
     *
     * 前缀匹配 + 倒序 + LIMIT 1，不数总行数：行数会被逻辑删除影响，
     * 删一张再建一张就会拿到已经用过的号。
     */
    default EleContractDO selectLastByNoPrefix(String prefix) {
        LambdaQueryWrapperX<EleContractDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.select(EleContractDO::getId, EleContractDO::getContractNo);
        wrapper.likeRight(EleContractDO::getContractNo, prefix);
        wrapper.orderByDesc(EleContractDO::getContractNo);
        wrapper.last("LIMIT 1");
        List<EleContractDO> list = selectList(wrapper);
        return list.isEmpty() ? null : list.get(0);
    }

    /**
     * 「生成 PDF」的状态推进：1 草稿 / 2 待签署 → 2 待签署
     *
     * 条件里放 1 和 2 而不是只放 1：生成过一次之后发现内容要改（
     * 改字段值会把状态退回 1），或者单纯想重新生成一份，都应当允许；
     * 而 3 已签署 / 4 已作废绝不允许 —— 这就是「签完的 PDF 不允许再改」的落地点。
     *
     * 用 {@code update(entity, wrapper)} 而不是 LambdaUpdateWrapper.set()：
     * sign_log 是 jsonb 列，wrapper.set() 走的是字符串绑定，PG 会直接报
     * "column sign_log is of type jsonb but expression is of type character varying"。
     * 只有实体字段上标的 JsonbTypeHandler 会被 MP 写进 SET 子句的类型处理器里。
     *
     * @return 影响行数；0 表示状态已被别人改掉（并发或已签署）
     */
    default int updatePdfGeneratedIfEditable(EleContractDO updateObj) {
        LambdaQueryWrapper<EleContractDO> wrapper = new LambdaQueryWrapperX<EleContractDO>()
                .eq(EleContractDO::getId, updateObj.getId())
                .in(EleContractDO::getStatus, List.of(1, 2));
        return update(updateObj, wrapper);
    }

    /**
     * 「签署」的条件更新：{@code UPDATE ... SET status = 3 WHERE id = ? AND status = 2}
     *
     * 为什么必须是条件更新而不是「先 select 判状态、再 updateById」：
     * 两个人同时点签署，两边都读到 status=2，两边都通过校验，最后写进去两枚章、
     * 两个签名、两条 sign_log，文件却只有一份 —— 客户拿到的合同和证据链对不上。
     * 把状态判断交给数据库这一行，影响 0 行就是「别人先签了」，直接报 CONTRACT_SIGN_CONFLICT。
     *
     * @return 影响行数；0 表示已被别人签署或状态已变更
     */
    default int updateSignedIfPending(EleContractDO updateObj) {
        LambdaQueryWrapper<EleContractDO> wrapper = new LambdaQueryWrapperX<EleContractDO>()
                .eq(EleContractDO::getId, updateObj.getId())
                .eq(EleContractDO::getStatus, 2);
        return update(updateObj, wrapper);
    }

    /** 作废：只在 1/2 状态生效，与 Service 的前置校验双保险 */
    default int updateVoidedIfDraftOrPending(Long id, String updater) {
        EleContractDO updateObj = new EleContractDO();
        updateObj.setId(id);
        updateObj.setStatus(4);
        updateObj.setUpdater(updater);
        LambdaQueryWrapper<EleContractDO> wrapper = new LambdaQueryWrapperX<EleContractDO>()
                .eq(EleContractDO::getId, id)
                .in(EleContractDO::getStatus, List.of(1, 2));
        return update(updateObj, wrapper);
    }

}
