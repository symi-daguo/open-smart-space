/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.edu.course;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.saas.controller.admin.edu.course.vo.EduCoursePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.edu.course.vo.EduCourseRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.edu.course.vo.EduCourseSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.edu.EduCourseDO;
import cn.iocoder.yudao.module.saas.service.edu.course.EduCourseService;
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
 * 管理后台 - 教育课程
 *
 * 权限前缀 saas:edu-course:*，按钮权限在 menu-edu.sql 里登记。
 */
@Tag(name = "管理后台 - 教育课程")
@RestController
@RequestMapping("/saas/edu-course")
@Validated
public class EduCourseController {

    @Resource
    private EduCourseService courseService;

    @PostMapping("/create")
    @Operation(summary = "创建课程")
    @PreAuthorize("@ss.hasPermission('saas:edu-course:create')")
    public CommonResult<Long> createCourse(@Valid @RequestBody EduCourseSaveReqVO createReqVO) {
        return success(courseService.createCourse(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新课程")
    @PreAuthorize("@ss.hasPermission('saas:edu-course:update')")
    public CommonResult<Boolean> updateCourse(@Valid @RequestBody EduCourseSaveReqVO updateReqVO) {
        courseService.updateCourse(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除课程")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:edu-course:delete')")
    public CommonResult<Boolean> deleteCourse(@RequestParam("id") Long id) {
        courseService.deleteCourse(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得课程")
    @Parameter(name = "id", description = "编号", required = true, example = "1")
    @PreAuthorize("@ss.hasPermission('saas:edu-course:query')")
    public CommonResult<EduCourseRespVO> getCourse(@RequestParam("id") Long id) {
        EduCourseDO course = courseService.getCourse(id);
        return success(BeanUtils.toBean(course, EduCourseRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "获得课程分页")
    @PreAuthorize("@ss.hasPermission('saas:edu-course:query')")
    public CommonResult<PageResult<EduCourseRespVO>> getCoursePage(@Valid EduCoursePageReqVO pageReqVO) {
        PageResult<EduCourseDO> pageResult = courseService.getCoursePage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, EduCourseRespVO.class));
    }

    @GetMapping("/list")
    @Operation(summary = "获得上架课程列表（下拉用）")
    @PreAuthorize("@ss.hasPermission('saas:edu-course:query')")
    public CommonResult<List<EduCourseRespVO>> getCourseList() {
        return success(BeanUtils.toBean(courseService.getCourseList(), EduCourseRespVO.class));
    }
}
