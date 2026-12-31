/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.edu.clazz;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import cn.iocoder.yudao.module.saas.controller.admin.edu.clazz.vo.EduClassPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.edu.clazz.vo.EduClassSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.edu.EduClassDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.edu.EduEnrollmentDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.edu.EduScheduleDO;
import cn.iocoder.yudao.module.saas.dal.mysql.edu.EduClassMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.edu.EduEnrollmentMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.edu.EduScheduleMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;

/**
 * 教育 - 班级 Service 实现
 */
@Service
@Validated
public class EduClassServiceImpl implements EduClassService {

    private static final ErrorCode CLASS_NOT_EXISTS = new ErrorCode(1_003_003_001, "班级不存在");
    private static final ErrorCode CLASS_CAPACITY_FULL = new ErrorCode(1_003_003_002, "班级名额已满");
    private static final ErrorCode CLASS_IN_USE = new ErrorCode(1_003_003_003, "该班级下还有 {} 个课次、{} 条报名，请先删除它们");

    @Resource
    private EduClassMapper classMapper;

    @Resource
    private EduScheduleMapper scheduleMapper;

    @Resource
    private EduEnrollmentMapper enrollmentMapper;

    @Override
    public Long createClass(EduClassSaveReqVO reqVO) {
        EduClassDO clazz = BeanUtils.toBean(reqVO, EduClassDO.class);
        clazz.setId(null);
        if (clazz.getEnrolled() == null) {
            clazz.setEnrolled(0);
        }
        classMapper.insert(clazz);
        return clazz.getId();
    }

    @Override
    public void updateClass(EduClassSaveReqVO reqVO) {
        validateClassExists(reqVO.getId());
        // enrolled 是报名链路维护的计数，不允许在编辑表单里被覆盖
        EduClassDO updateObj = BeanUtils.toBean(reqVO, EduClassDO.class);
        updateObj.setEnrolled(null);
        classMapper.updateById(updateObj);
    }

    @Override
    public void deleteClass(Long id) {
        validateClassExists(id);
        /*
         * 先数引用再删。
         *
         * 原来只校验「班级存在」—— 班级被删后，挂在它下面的课次和报名变成孤儿：
         * 排课/报名页的班级列全变成 "-"，考勤页按 classId 查课次返回空，
         * 现场点名的人会以为「系统坏了」。线上已经发生过一次。
         */
        Long scheduleCount = scheduleMapper.selectCount(EduScheduleDO::getClassId, id);
        Long enrollmentCount = enrollmentMapper.selectCount(EduEnrollmentDO::getClassId, id);
        if ((scheduleCount != null && scheduleCount > 0) || (enrollmentCount != null && enrollmentCount > 0)) {
            throw exception(CLASS_IN_USE, scheduleCount, enrollmentCount);
        }
        classMapper.deleteById(id);
    }

    @Override
    public EduClassDO getClass(Long id) {
        return validateClassExists(id);
    }

    @Override
    public PageResult<EduClassDO> getClassPage(EduClassPageReqVO reqVO) {
        return classMapper.selectPage(reqVO);
    }

    @Override
    public List<EduClassDO> getClassList() {
        return classMapper.selectList(new LambdaQueryWrapperX<EduClassDO>()
                .orderByDesc(EduClassDO::getId));
    }

    @Override
    public void increaseEnrolled(Long classId) {
        validateClassExists(classId);
        // 容量校验必须并进 UPDATE 的 WHERE，不能「先 select 判断再 +1」：
        // 两个并发审核都会读到 enrolled=19 < capacity=20，然后各自 +1 变成 21。
        // 数据库默认 READ COMMITTED 看不到对方未提交的 +1，加事务也挡不住。
        // 把条件写进 WHERE 后，同一行的 UPDATE 会串行化，后到的那个影响 0 行。
        int rows = classMapper.update(null, new LambdaUpdateWrapper<EduClassDO>()
                .setSql("enrolled = enrolled + 1")
                .eq(EduClassDO::getId, classId)
                .and(w -> w
                        .isNull(EduClassDO::getCapacity)          // 没设上限
                        .or().le(EduClassDO::getCapacity, 0)      // 0 表示不限
                        .or().apply("enrolled < capacity")));     // 有名额
        if (rows == 0) {
            throw exception(CLASS_CAPACITY_FULL);
        }
    }

    @Override
    public void decreaseEnrolled(Long classId) {
        classMapper.update(null, new LambdaUpdateWrapper<EduClassDO>()
                .setSql("enrolled = GREATEST(enrolled - 1, 0)")
                .eq(EduClassDO::getId, classId));
    }

    private EduClassDO validateClassExists(Long id) {
        if (id == null) {
            throw exception(CLASS_NOT_EXISTS);
        }
        EduClassDO clazz = classMapper.selectById(id);
        if (clazz == null) {
            throw exception(CLASS_NOT_EXISTS);
        }
        return clazz;
    }
}
