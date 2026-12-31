/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.edu.student;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.saas.controller.admin.edu.student.vo.EduStudentPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.edu.student.vo.EduStudentRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.edu.student.vo.EduStudentSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.edu.EduStudentDO;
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

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 管理后台 - 教育学员
 */
@Tag(name = "管理后台 - 教育学员")
@RestController
@RequestMapping("/saas/edu-student")
@Validated
public class EduStudentController {

    @Resource
    private EduStudentService studentService;

    @PostMapping("/create")
    @Operation(summary = "创建学员")
    @PreAuthorize("@ss.hasPermission('saas:edu-student:create')")
    public CommonResult<Long> createStudent(@Valid @RequestBody EduStudentSaveReqVO createReqVO) {
        return success(studentService.createStudent(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新学员")
    @PreAuthorize("@ss.hasPermission('saas:edu-student:update')")
    public CommonResult<Boolean> updateStudent(@Valid @RequestBody EduStudentSaveReqVO updateReqVO) {
        studentService.updateStudent(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除学员")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:edu-student:delete')")
    public CommonResult<Boolean> deleteStudent(@RequestParam("id") Long id) {
        studentService.deleteStudent(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得学员")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:edu-student:query')")
    public CommonResult<EduStudentRespVO> getStudent(@RequestParam("id") Long id) {
        EduStudentDO student = studentService.getStudent(id);
        return success(BeanUtils.toBean(student, EduStudentRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "获得学员分页")
    @PreAuthorize("@ss.hasPermission('saas:edu-student:query')")
    public CommonResult<PageResult<EduStudentRespVO>> getStudentPage(@Valid EduStudentPageReqVO pageReqVO) {
        PageResult<EduStudentDO> pageResult = studentService.getStudentPage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, EduStudentRespVO.class));
    }

    @GetMapping("/list")
    @Operation(summary = "获得学员列表（下拉用）")
    @PreAuthorize("@ss.hasPermission('saas:edu-student:query')")
    public CommonResult<List<EduStudentRespVO>> getStudentList() {
        return success(BeanUtils.toBean(studentService.getStudentList(), EduStudentRespVO.class));
    }
}
