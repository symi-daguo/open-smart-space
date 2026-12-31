/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.plan;

import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanDesignerRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanFloorplanSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanItemAddReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanItemPositionSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanRoomShapeSaveReqVO;

import java.util.List;

/**
 * 方案设计器 Service（户型图 / 房间轮廓 / 点位坐标）
 *
 * 为什么单开一个 Service 而不是往 {@link PlanService} 里塞：
 *   PlanService 是「配单算价」，它的写入口是「整体替换」——update 时先删房间再删明细重建。
 *   设计器要的是**单点、高频、幂等**的写入（拖一下就存一个坐标），
 *   两种写模型混在一个类里，早晚会出现「设计器保存时把用户刚调好的报价覆盖掉」。
 *   所以这里独立成 Service，只碰设计器自己的列，绝不改金额字段。
 */
public interface PlanDesignerService {

    /**
     * 方案可播放的场景（模板库 × 当前方案 现场解析）
     *
     * 演示页用：同一套场景模板能应用到任何方案，不依赖预先实例化。
     */
    java.util.List<cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanSceneRespVO> getPlanScenes(Long planId);

    /**
     * 纯解析重载：分享页拿到的是免登录版本的方案数据，不能走 planId 入口的权限校验
     */
    java.util.List<cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanSceneRespVO> getPlanScenes(PlanDesignerRespVO plan);

    /**
     * 只保存装修效果图（不动底图、房间、点位）
     *
     * <p>平台不生成图片：门店用任意工具生成好再导入。这个方法只负责落库，
     * 传空表示清空（册子会退回按房间矩形现画的平面图）。
     */
    void saveRenderImages(cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanFloorplanRenderReqVO reqVO);

    /**
     * 设计器聚合数据（只读）
     *
     * 一次返回：方案头 + 每张户型图（含图上的房间轮廓与点位）+ 未放置的房间/点位。
     * 调用前会校验方案归属门店（DeptScopeUtils.assertSameDept）。
     */
    PlanDesignerRespVO getDesignerData(Long planId);

    /**
     * 客户分享页用的聚合数据 —— <b>不校验门店归属</b>
     *
     * <p>调用前提：调用方已验过分享 token。
     * 返回内容仍需剥离价格后才可对外（见 {@code PlanShareServiceImpl#stripPrices}）。
     */
    PlanDesignerRespVO getPublicDesignerData(Long planId);

    /** 新增或修改户型图，返回户型图编号 */
    Long saveFloorplan(PlanFloorplanSaveReqVO reqVO);

    /** 删除户型图：图上还有房间时拒绝，并在错误信息里报出房间数 */
    void deleteFloorplan(Long id);

    /** 新增或修改房间轮廓，返回房间编号（id 为空即新建） */
    Long saveRoomShape(PlanRoomShapeSaveReqVO reqVO);

    /** 删除房间：房间内还有点位时拒绝 */
    void deleteRoom(Long id);

    /** 单个点位移动后立即保存（拖拽结束调用，不整页保存） */
    void saveItemPosition(PlanItemPositionSaveReqVO reqVO);

    /**
     * 点位绑定 / 解绑真实设备
     *
     * @param itemId   点位编号
     * @param deviceId 设备编号；null = 解绑
     */
    void bindItemDevice(Long itemId, Long deviceId);

    /**
     * 保存点位外观（图标 / 尺寸），传 null 的字段保持原值
     */
    void saveItemStyle(Long itemId, String iconKey, Integer pointSize);

    // ==================== 墙体 / 门窗 / 比例尺 ====================

    /** 新增或修改墙段；返回墙段编号 */
    Long saveWall(cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanWallSaveReqVO reqVO);

    /**
     * 点位设备控制：绑了 HA 实体走真实下发，没绑则写本地状态（虚拟设备）
     *
     * HA 是可选能力 —— 没装 HA 的客户也必须能把界面点起来。
     */
    cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanItemControlRespVO controlItem(
            cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanItemControlReqVO reqVO);

    /**
     * 分享页免登录控制：授权由分享 token 承担，这里只校验点位属于该方案
     */
    cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanItemControlRespVO controlItemForShare(
            Long planId,
            cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanItemControlReqVO reqVO,
            boolean demoOnly);

    /** 删墙段（连带删掉它上面的门窗开口） */
    void deleteWall(Long id);

    /** 新增或修改门窗开口；返回开口编号 */
    Long saveOpening(cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanOpeningSaveReqVO reqVO);

    void deleteOpening(Long id);

    // ==================== 户型图风格变体 ====================

    /**
     * 生成风格变体（服务端滤镜，不依赖外部生图账号）
     *
     * @param style "all" 一次生成全部内置风格；也支持单个风格键
     * @return 生成后该户型图的全部变体（含原图）
     */
    java.util.List<cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanFloorplanVariantRespVO>
            generateVariants(Long floorplanId, String style);

    /** 列出某张户型图的全部风格变体 */
    java.util.List<cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanFloorplanVariantRespVO>
            listVariants(Long floorplanId);

    /** 应用某个风格为当前底图（只换 URL，不动房间/点位坐标） */
    void applyVariant(Long floorplanId, Long variantId);

    /** 批量保存坐标（整页保存时调用），任一条不属于同一方案则整批拒绝 */
    void batchSavePositions(List<PlanItemPositionSaveReqVO> items);

    /** 从产品面板拖到画布：创建明细 + 写坐标，返回新点位编号 */
    Long addPoint(PlanItemAddReqVO reqVO);

    /** 删除点位（明细行物理删除，与方案删除时一致） */
    void deleteItem(Long id);

    /**
     * 导入外部户型设计器（house-plan-designer）导出的 v2 方案 JSON
     *
     * <p>房间只有标签点没有轮廓：服务端把墙中线节点化后用 JTS Polygonizer 求围合面，
     * 每个标签点匹配它所在的面，再按该面周边墙厚的一半内缩成净面积
     * （见 {@link RoomFaceDeriver}）。围合面推不出来的房间退回旧的"最近墙线夹取"，
     * 不让整份导入失败。
     * 点位按类型到产品库匹配产品，匹配不到的点位**跳过**（不编造 productId，
     * 也不留一条没有产品的明细 —— 那种行在报价页算不出钱）。
     */
    cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanDesignerImportRespVO importDesignerJson(
            cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanDesignerImportReqVO reqVO);

    /**
     * 按已存档的设计器 JSON 重算房间轮廓（修历史数据用，幂等）
     *
     * <p>读 plan_floorplan.designer_json 的墙与房间标签点，重跑同一套围合面算法，
     * 覆盖写回 plan_room 的 polygon / area_sqm / shape_type / rect_*。
     * 推导不出的房间保留原值。
     */
    cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanRoomRederiveRespVO rederiveRooms(Long planId);
}
