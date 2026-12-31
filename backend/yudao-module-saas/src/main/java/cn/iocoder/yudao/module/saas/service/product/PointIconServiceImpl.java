/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.product;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.PointIconPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.PointIconSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PointIconDO;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PointIconMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.PointIconErrorCode.*;

/**
 * 点位图图标 Service 实现
 *
 * 三件事必须在这里挡住，不能交给前端：
 *   1. icon_key 唯一 —— 设计器靠它认图标，重了就是「两个图标抢同一批历史点位」
 *   2. point_type 合法 —— 越界的类型会在设计器面板里落到「其他」分组，看着像丢数据
 *   3. 上传文件真的是图片且不过大 —— 图标在画布上只有 22px，512KB 已经绰绰有余
 */
@Service
@Validated
@Slf4j
public class PointIconServiceImpl implements PointIconService {

    /** 点位类型合法区间：1 灯 ~ 8 其他（与 plan_item.point_type 同一套码值） */
    private static final int TYPE_MIN = 1;
    private static final int TYPE_MAX = 8;

    /** 图标文件上限 512KB */
    private static final long MAX_IMAGE_BYTES = 512L * 1024L;

    /** infra 文件目录，便于运维按目录做备份与生命周期 */
    private static final String FILE_DIRECTORY = "point-icon";

    @Resource
    private PointIconMapper pointIconMapper;

    @Resource
    private FileApi infraFileApi;

    @Override
    public PageResult<PointIconDO> getPointIconPage(PointIconPageReqVO reqVO) {
        return pointIconMapper.selectPage(reqVO);
    }

    @Override
    public List<PointIconDO> getPointIconListAll(Integer pointType) {
        return pointIconMapper.selectEnabledList(pointType);
    }

    @Override
    public Map<Long, PointIconDO> getPointIconMap(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        return pointIconMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(PointIconDO::getId, icon -> icon, (a, b) -> a));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createPointIcon(PointIconSaveReqVO reqVO) {
        validatePointType(reqVO.getPointType());
        String iconKey = normalizeIconKey(reqVO.getIconKey());
        validateIconKeyUnique(iconKey, null);

        PointIconDO icon = BeanUtils.toBean(reqVO, PointIconDO.class);
        icon.setId(null);
        icon.setIconKey(iconKey);
        applyDefaults(icon);
        pointIconMapper.insert(icon);
        return icon.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updatePointIcon(PointIconSaveReqVO reqVO) {
        PointIconDO exists = validateExists(reqVO.getId());
        validatePointType(reqVO.getPointType());
        String iconKey = normalizeIconKey(reqVO.getIconKey());
        validateIconKeyUnique(iconKey, exists.getId());

        PointIconDO updateObj = BeanUtils.toBean(reqVO, PointIconDO.class);
        updateObj.setIconKey(iconKey);
        // enabled / sort 允许显式传 null 表示「不改」，交给 updateById 忽略 null
        pointIconMapper.updateById(updateObj);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deletePointIcon(Long id) {
        validateExists(id);
        pointIconMapper.deleteById(id);
    }

    /**
     * 上传图标图片
     *
     * 不把字节存进 prd_point_icon：位图进数据库会让每一次列表查询都拖着二进制，
     * 图标库一屏几十个图标就是几百 KB 的额外传输。表里只留 URL。
     *
     * type 传 null 而不是自己声明 image/png：infra 会用 Tika 按内容探测，
     * 自己声明而内容不符时 infra 的校验会直接拒绝（同 ContractFileStore 的说明）。
     */
    @Override
    public String uploadImage(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw exception(POINT_ICON_IMAGE_EMPTY);
        }
        if (file.getSize() > MAX_IMAGE_BYTES) {
            throw exception(POINT_ICON_IMAGE_TOO_LARGE);
        }
        String contentType = file.getContentType();
        if (contentType == null || !contentType.toLowerCase().startsWith("image/")) {
            throw exception(POINT_ICON_IMAGE_NOT_IMAGE);
        }
        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException ex) {
            // 读取上传流失败是客户端中断，按「内容为空」报比抛出 IO 异常更可读
            log.warn("[uploadImage] 读取上传文件失败：{}", ex.getMessage());
            throw exception(POINT_ICON_IMAGE_EMPTY);
        }
        return infraFileApi.createFile(content, file.getOriginalFilename(), FILE_DIRECTORY, null);
    }

    // ==================== 私有方法 ====================

    private PointIconDO validateExists(Long id) {
        PointIconDO icon = id == null ? null : pointIconMapper.selectById(id);
        if (icon == null) {
            throw exception(POINT_ICON_NOT_EXISTS);
        }
        return icon;
    }

    /**
     * 标识归一化：去空格 + 转小写
     *
     * 用户从设计稿里复制过来的 key 经常带首尾空格或大写；
     * 直接拒绝会让人反复试，归一化之后「Light-Ceiling 」和「light-ceiling」
     * 被视为同一个 key，唯一性校验也才有意义。
     */
    private String normalizeIconKey(String iconKey) {
        return iconKey == null ? null : iconKey.trim().toLowerCase();
    }

    /**
     * 标识唯一性
     *
     * 只做提示性校验，真正的兜底是数据库上的 uk_prd_point_icon_key：
     * 两个请求同时通过这里时，唯一索引会拦住后一个。
     *
     * @param id 修改时传自身 id，校验时要排除自己
     */
    private void validateIconKeyUnique(String iconKey, Long id) {
        PointIconDO exists = pointIconMapper.selectByIconKey(iconKey);
        if (exists != null && !Objects.equals(exists.getId(), id)) {
            throw exception(POINT_ICON_KEY_DUPLICATE, iconKey);
        }
    }

    private void validatePointType(Integer pointType) {
        if (pointType == null || pointType < TYPE_MIN || pointType > TYPE_MAX) {
            throw exception(POINT_ICON_TYPE_INVALID);
        }
    }

    /**
     * 默认值
     *
     * enabled 默认启用、sort 默认 0：新建一个图标时没人会先去想这两个字段，
     * 落成 null 会让「按启用筛选」的列表查不到它（NULL 不等于 true）。
     */
    private void applyDefaults(PointIconDO icon) {
        if (icon.getSort() == null) {
            icon.setSort(0);
        }
        if (icon.getEnabled() == null) {
            icon.setEnabled(true);
        }
    }
}
