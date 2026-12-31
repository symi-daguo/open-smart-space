/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.plan;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/**
 * 方案户型图 DO
 *
 * 一张图 = 一张底图 + 一个比例尺。房间挂在图上，点位挂在房间上。
 *
 * 为什么必须继承 {@link TenantBaseDO}：
 *   租户拦截器只看 TableInfo 的实体类型（TenantDatabaseInterceptor#computeIgnoreTable），
 *   没有 DO 的表、或者 DO 不继承 TenantBaseDO 的表都会被判定为「忽略租户」——
 *   新表不写 DO，租户隔离直接失效，这是本项目的头号踩坑。
 *
 * 坐标系：image_width / image_height 是**原图像素**尺寸，房间轮廓与点位坐标
 * 全部以原图左上角为原点。前端显示时再统一缩放，换分辨率不会让点位漂移。
 */
@TableName(value = "plan_floorplan", autoResultMap = true)
@Data
@EqualsAndHashCode(callSuper = true)
public class PlanFloorplanDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long planId;

    /** 楼层名，如「一层平面图」 */
    private String name;

    private String imageUrl;

    /**
     * 户型渲染图（装修彩图），浅色 / 深色各一张
     *
     * <p>imageUrl 是设计器里的线稿底图，点位坐标按它算，不能动；
     * 这两列是给客户看的「装完什么样」，跟着册子主题切换。
     */
    private String renderImageLight;

    private String renderImageDark;

    /** 原图像素宽 */
    private Integer imageWidth;
    /** 原图像素高 */
    private Integer imageHeight;

    /** 比例尺：1 米 = 多少像素；空表示未标定，算不出实际面积 */
    private BigDecimal scaleRatio;

    /**
     * 楼层净高（米）
     *
     * <p>光斑直径 D = 2 × 层高 × tan(光束角/2)。老房 2.4~2.6m、平层 2.8~2.9m、
     * 别墅挑高 3.2m+，层高差 0.4m 光斑就差 15~30% —— 不区分的话，
     * 同一盏灯在两张图上会圈出不一样大的光。
     */
    private java.math.BigDecimal ceilingHeight;

    /**
     * 平面图裁剪范围（原图像素坐标）
     *
     * <p>四列全空 = 前端按像素自动检测建筑范围；填了就按填的裁。
     * 自动检测在浅色地板 / 带阴影的渲染图 / 扫描件上会留边或切多，这四列是手动兜底。
     */
    private java.math.BigDecimal cropX;
    private java.math.BigDecimal cropY;
    private java.math.BigDecimal cropW;
    private java.math.BigDecimal cropH;

    /**
     * 比例尺：原图像素 / 真实米。
     *
     * 只在算 WiFi 路径损耗时用（PL 公式里的 d 必须是真实米数）。
     * 光照遮挡是纯几何，不需要它 —— 所以没标定时只禁用热力图，不影响画布。
     */
    private BigDecimal pixelsPerMeter;

    /** 楼层序号，从 1 开始 */
    private Integer floorIndex;
    private Integer sort;

    /**
     * 家具清单 JSON（外部设计器导出的 furniture 数组，原样存储；渲染时前端解析）
     *
     * <p>不拆成表：家具只被画布读、从不单独查询或改单个，拆表换来的是建表 + 迁移 + 一堆
     * CRUD，收益为零。字段由设计器定义（type/w/d/h/color/rot…），以后还会加，
     * 所以这里只当字符串存，不映射成对象 —— 映射一次就丢一次未知字段。
     */
    private String furnitureJson;

    /**
     * 外部设计器的原始方案 JSON（整份原样存储）
     *
     * <p>用途：客户 3D 展示页从库里取出这份 JSON，写入设计器的 localStorage 再加载，
     * 从而用设计器的渲染效果展示**我们库里的方案**——不做任何格式转换，也不会丢字段。
     * 单方案约 12KB，text 足够。
     */
    private String designerJson;

    /** 乐观锁版本号；随方案快照保存一并递增 */
    private Integer revision;
}
