/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.product;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.PointIconPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.PointIconSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PointIconDO;
import org.springframework.web.multipart.MultipartFile;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 点位图图标 Service
 *
 * 读接口（page / list-all）不带权限前缀的额外逻辑，写接口在 Controller 上做 @PreAuthorize。
 */
public interface PointIconService {

    /**
     * 分页查询图标
     *
     * @param reqVO 名称 / 标识 / 类型 / 启用状态
     * @return 按类型 → 排序号 升序
     */
    PageResult<PointIconDO> getPointIconPage(PointIconPageReqVO reqVO);

    /**
     * 取全部启用的图标（不分页）
     *
     * @param pointType 为空表示全部类型
     * @return 设计器面板 / 产品表单下拉用
     */
    List<PointIconDO> getPointIconListAll(Integer pointType);

    /**
     * 按编号批量取图标（产品列表回填图标信息用）
     *
     * 故意不筛 enabled：产品引用了某个图标之后，图标被停用也应该还能画出预览，
     * 否则产品列表里的图标会莫名其妙消失。
     *
     * @param ids 图标编号集合，空集合返回空 Map
     * @return key = 图标编号
     */
    Map<Long, PointIconDO> getPointIconMap(Collection<Long> ids);

    /**
     * 新增图标
     *
     * @param reqVO 图标信息
     * @return 新图标编号
     */
    Long createPointIcon(PointIconSaveReqVO reqVO);

    /**
     * 修改图标
     *
     * @param reqVO 图标信息，必须带 id
     */
    void updatePointIcon(PointIconSaveReqVO reqVO);

    /**
     * 删除图标（逻辑删除）
     *
     * 不校验「有没有产品在用」：删掉之后产品只是回到「未选图标」，
     * 而拦住删除会让一个误建的图标永远清不掉，成本更高。
     *
     * @param id 图标编号
     */
    void deletePointIcon(Long id);

    /**
     * 上传图标图片
     *
     * @param file 图片文件（PNG / JPG / SVG / WEBP，≤ 512KB）
     * @return 可访问的文件地址
     */
    String uploadImage(MultipartFile file);
}
