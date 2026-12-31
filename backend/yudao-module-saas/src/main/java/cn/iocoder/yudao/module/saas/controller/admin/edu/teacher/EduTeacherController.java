/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.edu.teacher;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.saas.controller.admin.edu.teacher.vo.EduTeacherPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.edu.teacher.vo.EduTeacherRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.edu.teacher.vo.EduTeacherSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.edu.EduTeacherDO;
import cn.iocoder.yudao.module.saas.service.edu.teacher.EduTeacherService;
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
 * 管理后台 - 教育讲师
 */
@Tag(name = "管理后台 - 教育讲师")
@RestController
@RequestMapping("/saas/edu-teacher")
@Validated
public class EduTeacherController {

    @Resource
    private EduTeacherService teacherService;

    @PostMapping("/create")
    @Operation(summary = "创建讲师")
    @PreAuthorize("@ss.hasPermission('saas:edu-teacher:create')")
    public CommonResult<Long> createTeacher(@Valid @RequestBody EduTeacherSaveReqVO createReqVO) {
        return success(teacherService.createTeacher(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新讲师")
    @PreAuthorize("@ss.hasPermission('saas:edu-teacher:update')")
    public CommonResult<Boolean> updateTeacher(@Valid @RequestBody EduTeacherSaveReqVO updateReqVO) {
        teacherService.updateTeacher(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除讲师")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:edu-teacher:delete')")
    public CommonResult<Boolean> deleteTeacher(@RequestParam("id") Long id) {
        teacherService.deleteTeacher(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得讲师")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:edu-teacher:query')")
    public CommonResult<EduTeacherRespVO> getTeacher(@RequestParam("id") Long id) {
        EduTeacherDO teacher = teacherService.getTeacher(id);
        return success(BeanUtils.toBean(teacher, EduTeacherRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "获得讲师分页")
    @PreAuthorize("@ss.hasPermission('saas:edu-teacher:query')")
    public CommonResult<PageResult<EduTeacherRespVO>> getTeacherPage(@Valid EduTeacherPageReqVO pageReqVO) {
        PageResult<EduTeacherDO> pageResult = teacherService.getTeacherPage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, EduTeacherRespVO.class));
    }

    @GetMapping("/list")
    @Operation(summary = "获得启用中的讲师列表（下拉用）")
    @PreAuthorize("@ss.hasPermission('saas:edu-teacher:query')")
    public CommonResult<List<EduTeacherRespVO>> getTeacherList() {
        return success(BeanUtils.toBean(teacherService.getTeacherList(), EduTeacherRespVO.class));
    }
}
