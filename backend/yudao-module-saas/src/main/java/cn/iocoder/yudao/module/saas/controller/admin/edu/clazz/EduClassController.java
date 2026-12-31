/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.edu.clazz;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.saas.controller.admin.edu.clazz.vo.EduClassPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.edu.clazz.vo.EduClassRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.edu.clazz.vo.EduClassSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.edu.EduClassDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.edu.EduCourseDO;
import cn.iocoder.yudao.module.saas.service.edu.clazz.EduClassService;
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
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 管理后台 - 教育班级
 */
@Tag(name = "管理后台 - 教育班级")
@RestController
@RequestMapping("/saas/edu-class")
@Validated
public class EduClassController {

    @Resource
    private EduClassService classService;
    @Resource
    private EduCourseService courseService;

    @PostMapping("/create")
    @Operation(summary = "创建班级")
    @PreAuthorize("@ss.hasPermission('saas:edu-class:create')")
    public CommonResult<Long> createClass(@Valid @RequestBody EduClassSaveReqVO createReqVO) {
        return success(classService.createClass(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新班级")
    @PreAuthorize("@ss.hasPermission('saas:edu-class:update')")
    public CommonResult<Boolean> updateClass(@Valid @RequestBody EduClassSaveReqVO updateReqVO) {
        classService.updateClass(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除班级")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:edu-class:delete')")
    public CommonResult<Boolean> deleteClass(@RequestParam("id") Long id) {
        classService.deleteClass(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得班级")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:edu-class:query')")
    public CommonResult<EduClassRespVO> getClass(@RequestParam("id") Long id) {
        EduClassDO clazz = classService.getClass(id);
        EduClassRespVO vo = BeanUtils.toBean(clazz, EduClassRespVO.class);
        fillCourseName(List.of(vo));
        return success(vo);
    }

    @GetMapping("/page")
    @Operation(summary = "获得班级分页")
    @PreAuthorize("@ss.hasPermission('saas:edu-class:query')")
    public CommonResult<PageResult<EduClassRespVO>> getClassPage(@Valid EduClassPageReqVO pageReqVO) {
        PageResult<EduClassDO> pageResult = classService.getClassPage(pageReqVO);
        PageResult<EduClassRespVO> voPage = BeanUtils.toBean(pageResult, EduClassRespVO.class);
        fillCourseName(voPage.getList());
        return success(voPage);
    }

    @GetMapping("/list")
    @Operation(summary = "获得班级列表（下拉用）")
    @PreAuthorize("@ss.hasPermission('saas:edu-class:query')")
    public CommonResult<List<EduClassRespVO>> getClassList() {
        List<EduClassRespVO> list = BeanUtils.toBean(classService.getClassList(), EduClassRespVO.class);
        fillCourseName(list);
        return success(list);
    }

    /** 回填课程名：列表页要显示「课程」而不是一串 id，否则关联关系在界面上看不出来 */
    private void fillCourseName(List<EduClassRespVO> list) {
        if (list == null || list.isEmpty()) {
            return;
        }
        Map<Long, String> courseNameMap = courseService.getCourseList().stream()
                .collect(Collectors.toMap(EduCourseDO::getId, EduCourseDO::getName, (a, b) -> a));
        // 兜底：课程已下架/被删但班级还在引用。批量查一次，不能逐条 getCourse —— 课程
        // 逻辑删除后 getCourse 会抛异常，整页跟着 500，而且逐条查还是 N+1
        List<Long> missingIds = list.stream()
                .map(EduClassRespVO::getCourseId)
                .filter(Objects::nonNull)
                .filter(courseId -> !courseNameMap.containsKey(courseId))
                .distinct()
                .collect(Collectors.toList());
        if (!missingIds.isEmpty()) {
            courseService.getCourseListByIds(missingIds)
                    .forEach(c -> courseNameMap.put(c.getId(), c.getName()));
        }
        list.stream()
                .filter(v -> v.getCourseId() != null && courseNameMap.containsKey(v.getCourseId()))
                .forEach(v -> v.setCourseName(courseNameMap.get(v.getCourseId())));
    }
}
