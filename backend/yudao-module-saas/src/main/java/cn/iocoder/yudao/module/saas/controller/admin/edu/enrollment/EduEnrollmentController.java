/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.edu.enrollment;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.saas.controller.admin.edu.enrollment.vo.EduEnrollmentPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.edu.enrollment.vo.EduEnrollmentRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.edu.enrollment.vo.EduEnrollmentSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.edu.EduClassDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.edu.EduEnrollmentDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.edu.EduStudentDO;
import cn.iocoder.yudao.module.saas.service.edu.clazz.EduClassService;
import cn.iocoder.yudao.module.saas.service.edu.enrollment.EduEnrollmentService;
import cn.iocoder.yudao.module.saas.service.edu.student.EduStudentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 管理后台 - 教育报名
 *
 * 报名是学员与班级的连接点，列表必须回填姓名/班级名，否则界面上只有 id，看不出关联。
 */
@Tag(name = "管理后台 - 教育报名")
@RestController
@RequestMapping("/saas/edu-enrollment")
@Validated
public class EduEnrollmentController {

    @Resource
    private EduEnrollmentService enrollmentService;
    @Resource
    private EduStudentService studentService;
    @Resource
    private EduClassService classService;

    @PostMapping("/create")
    @Operation(summary = "创建报名")
    @PreAuthorize("@ss.hasPermission('saas:edu-enrollment:create')")
    public CommonResult<Long> createEnrollment(@Valid @RequestBody EduEnrollmentSaveReqVO createReqVO) {
        return success(enrollmentService.createEnrollment(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新报名")
    @PreAuthorize("@ss.hasPermission('saas:edu-enrollment:update')")
    public CommonResult<Boolean> updateEnrollment(@Valid @RequestBody EduEnrollmentSaveReqVO updateReqVO) {
        enrollmentService.updateEnrollment(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除报名")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:edu-enrollment:delete')")
    public CommonResult<Boolean> deleteEnrollment(@RequestParam("id") Long id) {
        enrollmentService.deleteEnrollment(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得报名")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:edu-enrollment:query')")
    public CommonResult<EduEnrollmentRespVO> getEnrollment(@RequestParam("id") Long id) {
        EduEnrollmentDO enrollment = enrollmentService.getEnrollment(id);
        EduEnrollmentRespVO vo = BeanUtils.toBean(enrollment, EduEnrollmentRespVO.class);
        fillNames(List.of(vo));
        return success(vo);
    }

    @GetMapping("/page")
    @Operation(summary = "获得报名分页")
    @PreAuthorize("@ss.hasPermission('saas:edu-enrollment:query')")
    public CommonResult<PageResult<EduEnrollmentRespVO>> getEnrollmentPage(@Valid EduEnrollmentPageReqVO pageReqVO) {
        PageResult<EduEnrollmentDO> pageResult = enrollmentService.getEnrollmentPage(pageReqVO);
        PageResult<EduEnrollmentRespVO> voPage = BeanUtils.toBean(pageResult, EduEnrollmentRespVO.class);
        fillNames(voPage.getList());
        return success(voPage);
    }

    @PutMapping("/approve")
    @Operation(summary = "审核通过（占用名额）")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:edu-enrollment:update')")
    public CommonResult<Boolean> approve(@RequestParam("id") Long id) {
        enrollmentService.approve(id);
        return success(true);
    }

    @PutMapping("/reject")
    @Operation(summary = "审核驳回")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:edu-enrollment:update')")
    public CommonResult<Boolean> reject(@RequestParam("id") Long id) {
        enrollmentService.reject(id);
        return success(true);
    }

    @PutMapping("/cancel")
    @Operation(summary = "取消报名（释放名额）")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:edu-enrollment:update')")
    public CommonResult<Boolean> cancel(@RequestParam("id") Long id) {
        enrollmentService.cancel(id);
        return success(true);
    }

    /** 回填学员姓名 / 手机号 / 班级名 */
    private void fillNames(List<EduEnrollmentRespVO> list) {
        if (list == null || list.isEmpty()) {
            return;
        }
        List<EduEnrollmentRespVO> valid = list.stream().filter(Objects::nonNull).collect(Collectors.toList());
        Map<Long, EduStudentDO> studentMap = studentService.getStudentList().stream()
                .collect(Collectors.toMap(EduStudentDO::getId, s -> s, (a, b) -> a));
        Map<Long, EduClassDO> classMap = classService.getClassList().stream()
                .collect(Collectors.toMap(EduClassDO::getId, c -> c, (a, b) -> a));
        for (EduEnrollmentRespVO vo : valid) {
            EduStudentDO s = studentMap.get(vo.getStudentId());
            if (s != null) {
                vo.setStudentName(s.getName());
                vo.setStudentPhone(s.getPhone());
            }
            EduClassDO c = classMap.get(vo.getClassId());
            if (c != null) {
                vo.setClassName(c.getName());
            }
        }
    }
}
