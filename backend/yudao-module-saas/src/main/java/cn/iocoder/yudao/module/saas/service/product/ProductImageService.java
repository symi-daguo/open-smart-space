/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.product;

import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductImageBatchCreateReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductImageGroupRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductImageGroupSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductImageRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductImageSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductImageSetMainReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductImageSortReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductImageUpdateReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductImageDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductImageGroupDO;
import cn.iocoder.yudao.module.saas.dal.mysql.product.ProductImageGroupCount;
import cn.iocoder.yudao.module.saas.dal.mysql.product.ProductImageGroupMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.product.ProductImageMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.product.ProductMapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.ProductImageErrorCode.*;

/**
 * 产品图片 Service
 *
 * 三件事，按重要性排：
 *   1. 12,102 个产品导入时，把「图片（多张）」那一列逐条落到 prd_product_image
 *      （saveImportImages）。这一条明天就要用，改坏了 1.2 万个产品的图全丢。
 *   2. prd_product.image_url 与 image_type = 1 的那条记录保持一致 ——
 *      image_url 是列表页在用的快捷字段，只改图片表不改它，列表页就不刷新。
 *   3. 分组树与防环。分组总量只有几十个，一次查全量在内存里组树，绝不递归查库。
 *
 * 为什么不拆 interface + impl：本类没有第二套实现，也不需要 mock，
 * 拆成两个文件只会让「改一个方法要跳两次」（和 ProductImportService 的取舍一致）。
 */
@Service
@Validated
@Slf4j
public class ProductImageService {

    /** 单个产品最多挂多少张图。原系统最多的产品挂 8 张，20 是留了余量后的封顶 */
    public static final int MAX_IMAGES_PER_PRODUCT = 20;

    /** 导入时批量判断「哪些产品已经有图」的分片大小：一次 IN 1000 个 id 在 PG 上很轻 */
    private static final int PRODUCT_CHUNK = 1000;

    /** prd_image_group.name 是 varchar(64) */
    private static final int GROUP_NAME_MAX = 64;

    private static final String DEFAULT_TYPE_NAME = "其他";

    /** 图片类型字典。前端不该自己再维护一份，中文名由后端给 */
    private static final Map<Integer, String> TYPE_NAMES = new LinkedHashMap<>();

    static {
        TYPE_NAMES.put(1, "主图");
        TYPE_NAMES.put(2, "场景图");
        TYPE_NAMES.put(3, "参数图");
        TYPE_NAMES.put(4, "安装图");
        TYPE_NAMES.put(5, DEFAULT_TYPE_NAME);
    }

    @Resource
    private ProductImageGroupMapper groupMapper;
    @Resource
    private ProductImageMapper imageMapper;
    @Resource
    private ProductMapper productMapper;

    // ==================== 分组 ====================

    /**
     * 分组树（含图片数）
     *
     * 一次查全部 + 一次 GROUP BY 统计，内存组树。分组最多几十个，
     * 递归查库（每个节点一次 selectList）在左树上会转好几秒。
     */
    public List<ProductImageGroupRespVO> getGroupTree() {
        List<ProductImageGroupDO> groups = groupMapper.selectListAllOrdered();
        Map<Long, Integer> counts = loadGroupCounts();

        Map<Long, ProductImageGroupRespVO> voMap = new LinkedHashMap<>();
        for (ProductImageGroupDO g : groups) {
            ProductImageGroupRespVO vo = BeanUtils.toBean(g, ProductImageGroupRespVO.class);
            int own = counts.getOrDefault(g.getId(), 0);
            vo.setImageCount(own);
            vo.setTotalImageCount(own);
            vo.setChildren(new ArrayList<>());
            voMap.put(g.getId(), vo);
        }

        List<ProductImageGroupRespVO> roots = new ArrayList<>();
        for (ProductImageGroupDO g : groups) {
            ProductImageGroupRespVO vo = voMap.get(g.getId());
            Long parentId = normalizeParentId(g.getParentId());
            ProductImageGroupRespVO parent = voMap.get(parentId);
            // 父节点找不到（脏数据 / 父级被硬删）时当顶级挂出来，不能把这条分组藏掉
            if (parent == null || Objects.equals(parentId, g.getId())) {
                roots.add(vo);
            } else {
                parent.getChildren().add(vo);
            }
        }

        // 汇总到父级：父组显示的是「本组 + 子组一共多少张」，否则用户看到父组有图却删不掉会困惑
        for (ProductImageGroupRespVO root : roots) {
            sumImageCount(root);
        }
        sortTree(roots);
        return roots;
    }

    private Map<Long, Integer> loadGroupCounts() {
        Map<Long, Integer> counts = new HashMap<>();
        for (ProductImageGroupCount c : imageMapper.selectCountGroupByGroupId()) {
            if (c.getGroupId() != null) {
                counts.put(c.getGroupId(), c.getImageCount() == null ? 0 : c.getImageCount());
            }
        }
        return counts;
    }

    private int sumImageCount(ProductImageGroupRespVO node) {
        int total = node.getImageCount() == null ? 0 : node.getImageCount();
        for (ProductImageGroupRespVO child : node.getChildren()) {
            total += sumImageCount(child);
        }
        node.setTotalImageCount(total);
        return total;
    }

    private void sortTree(List<ProductImageGroupRespVO> nodes) {
        nodes.sort(Comparator
                .comparing((ProductImageGroupRespVO n) -> n.getSort() == null ? Integer.MAX_VALUE : n.getSort())
                .thenComparing(ProductImageGroupRespVO::getId));
        for (ProductImageGroupRespVO n : nodes) {
            sortTree(n.getChildren());
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public Long createGroup(ProductImageGroupSaveReqVO reqVO) {
        Long parentId = normalizeParentId(reqVO.getParentId());
        String name = trimName(reqVO.getName());
        validateParent(parentId, null);
        if (groupMapper.selectByParentAndName(parentId, name, null) != null) {
            throw exception(GROUP_NAME_DUPLICATE, name);
        }

        ProductImageGroupDO group = new ProductImageGroupDO();
        group.setName(name);
        group.setParentId(parentId);
        group.setSort(reqVO.getSort() != null ? reqVO.getSort() : nextGroupSort(parentId));
        group.setRemark(reqVO.getRemark());
        groupMapper.insert(group);
        return group.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateGroup(ProductImageGroupSaveReqVO reqVO) {
        ProductImageGroupDO exists = groupMapper.selectById(reqVO.getId());
        if (exists == null) {
            throw exception(GROUP_NOT_EXISTS);
        }
        Long parentId = normalizeParentId(reqVO.getParentId());
        String name = trimName(reqVO.getName());
        // 防环放在重名检查之前：把分组挂到自己子节点下时，报「重名」会让人完全摸不着头脑
        validateParent(parentId, reqVO.getId());
        if (groupMapper.selectByParentAndName(parentId, name, reqVO.getId()) != null) {
            throw exception(GROUP_NAME_DUPLICATE, name);
        }

        ProductImageGroupDO updateObj = new ProductImageGroupDO();
        updateObj.setId(reqVO.getId());
        updateObj.setName(name);
        updateObj.setParentId(parentId);
        updateObj.setSort(reqVO.getSort());
        updateObj.setRemark(reqVO.getRemark());
        groupMapper.updateById(updateObj);
    }

    /**
     * 删除分组
     *
     * 有子组或有图就拒绝 —— 静默把子组变成孤儿、把图的 group_id 悬空，
     * 用户下次打开分组页只会看到「图不见了」，查起来极其麻烦。
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteGroup(Long id) {
        ProductImageGroupDO exists = groupMapper.selectById(id);
        if (exists == null) {
            throw exception(GROUP_NOT_EXISTS);
        }
        Long childCount = groupMapper.selectCountByParentId(id);
        if (childCount != null && childCount > 0) {
            throw exception(GROUP_HAS_CHILDREN, exists.getName(), childCount);
        }
        Long imageCount = imageMapper.selectCountByGroupId(id);
        if (imageCount != null && imageCount > 0) {
            throw exception(GROUP_HAS_IMAGES, exists.getName(), imageCount);
        }
        groupMapper.deleteById(id);
    }

    /**
     * 校验父分组：存在、不超两级、不成环
     *
     * @param selfId 修改时传自己的 id（新增传 null）：用来拦「父级选了自己或自己的后代」
     */
    private void validateParent(Long parentId, Long selfId) {
        if (parentId == null || parentId == 0L) {
            return;
        }
        ProductImageGroupDO parent = groupMapper.selectById(parentId);
        if (parent == null) {
            throw exception(GROUP_PARENT_NOT_EXISTS);
        }
        if (selfId != null) {
            if (Objects.equals(parentId, selfId)) {
                throw exception(GROUP_MOVE_INTO_SELF);
            }
            // 一次查全量再内存遍历，避免「顺着 parent 链往上爬」的死循环风险
            Set<Long> descendants = collectDescendantIds(selfId);
            if (descendants.contains(parentId)) {
                throw exception(GROUP_MOVE_INTO_SELF);
            }
        }
        if (normalizeParentId(parent.getParentId()) != 0L) {
            throw exception(GROUP_LEVEL_EXCEEDED);
        }
    }

    /** 收集某个分组的所有后代 id（内存 BFS，一次查库） */
    private Set<Long> collectDescendantIds(Long rootId) {
        List<ProductImageGroupDO> all = groupMapper.selectListAllOrdered();
        Map<Long, List<Long>> childrenOf = new HashMap<>();
        for (ProductImageGroupDO g : all) {
            childrenOf.computeIfAbsent(normalizeParentId(g.getParentId()), k -> new ArrayList<>()).add(g.getId());
        }
        Set<Long> result = new HashSet<>();
        List<Long> queue = new ArrayList<>(childrenOf.getOrDefault(rootId, List.of()));
        while (!queue.isEmpty()) {
            Long cur = queue.remove(queue.size() - 1);
            if (!result.add(cur)) {
                continue;   // 脏数据成环时也要能退出，不会死循环
            }
            queue.addAll(childrenOf.getOrDefault(cur, List.of()));
        }
        return result;
    }

    private int nextGroupSort(Long parentId) {
        List<ProductImageGroupDO> siblings = groupMapper.selectList(ProductImageGroupDO::getParentId, parentId);
        int max = 0;
        for (ProductImageGroupDO g : siblings) {
            if (g.getSort() != null) {
                max = Math.max(max, g.getSort());
            }
        }
        return max + 1;
    }

    /** 顶级统一存 0：列允许 NULL，但 NULL 会让「同一父级下不重名」的唯一索引失效 */
    private static Long normalizeParentId(Long parentId) {
        return parentId == null ? ProductImageGroupDO.ROOT_PARENT_ID : parentId;
    }

    private static String trimName(String name) {
        if (name == null || name.isBlank()) {
            throw exception(GROUP_NAME_REQUIRED);
        }
        return name.trim();
    }

    // ==================== 图片查询 ====================

    /**
     * 图片列表
     *
     * 两个入口共用一个接口：
     *   - 产品编辑弹窗：传 productId，拿这个产品的全部图；
     *   - 分组管理页：传 groupId，拿这个分组的全部图（顺带填产品名）。
     * 两个都不传时返回空列表，不做全表扫描。
     */
    public List<ProductImageRespVO> getImageList(Long productId, Long groupId) {
        List<ProductImageDO> images;
        if (productId != null) {
            images = imageMapper.selectListByProductId(productId);
        } else if (groupId != null) {
            images = imageMapper.selectListByGroupId(groupId);
        } else {
            return new ArrayList<>();
        }
        List<ProductImageRespVO> list = BeanUtils.toBean(images, ProductImageRespVO.class);
        list.forEach(this::fillTypeName);

        // 分组页要显示「这张图是哪个产品的」：一次 selectByIds 批量填，不逐条查
        if (productId == null && !images.isEmpty()) {
            Set<Long> productIds = new LinkedHashSet<>();
            images.forEach(i -> {
                if (i.getProductId() != null) {
                    productIds.add(i.getProductId());
                }
            });
            Map<Long, String> nameMap = new HashMap<>();
            for (ProductDO p : productMapper.selectByIds(productIds)) {
                nameMap.put(p.getId(), p.getName());
            }
            list.forEach(vo -> vo.setProductName(nameMap.get(vo.getProductId())));
        }
        return list;
    }

    private void fillTypeName(ProductImageRespVO vo) {
        Integer type = vo.getImageType();
        vo.setMain(Objects.equals(type, ProductImageDO.TYPE_MAIN));
        vo.setImageTypeName(TYPE_NAMES.getOrDefault(type, DEFAULT_TYPE_NAME));
    }

    // ==================== 图片写操作 ====================

    @Transactional(rollbackFor = Exception.class)
    public Long createImage(ProductImageSaveReqVO reqVO) {
        ProductDO product = validateProduct(reqVO.getProductId());
        String url = normalizeUrl(reqVO.getUrl());
        int type = validateImageType(reqVO.getImageType());

        if (imageMapper.selectByProductAndUrl(product.getId(), url) != null) {
            throw exception(IMAGE_URL_DUPLICATE);
        }
        if (reqVO.getGroupId() != null) {
            validateGroupExists(reqVO.getGroupId());
        }

        // 产品一张图都没有时，不管前端传的是什么类型，这张就是主图：
        // 否则列表页（读 prd_product.image_url）会一直是空白
        boolean hasAny = imageMapper.selectCount(ProductImageDO::getProductId, product.getId()) > 0;
        boolean firstImage = !hasAny;
        int finalType = firstImage ? ProductImageDO.TYPE_MAIN : type;
        if (finalType == ProductImageDO.TYPE_MAIN) {
            demoteMainImages(product.getId(), null);
        }

        ProductImageDO image = new ProductImageDO();
        image.setProductId(product.getId());
        image.setUrl(url);
        image.setImageType(finalType);
        image.setGroupId(reqVO.getGroupId());
        image.setSort(reqVO.getSort() != null ? reqVO.getSort() : nextImageSort(product.getId()));
        image.setFileSize(reqVO.getFileSize());
        image.setWidth(reqVO.getWidth());
        image.setHeight(reqVO.getHeight());
        imageMapper.insert(image);

        if (finalType == ProductImageDO.TYPE_MAIN) {
            syncProductMainImage(product, url);
        }
        return image.getId();
    }

    /**
     * 改归类：类型 / 分组 / 排序
     *
     * 只改传了的字段（updateById 忽略 null），所以前端可以只提交变化的那一项。
     * 改成主图时同样要先降级旧主图，否则会撞 uk_prd_product_image_main。
     */
    @Transactional(rollbackFor = Exception.class)
    public void updateImage(ProductImageUpdateReqVO reqVO) {
        ProductImageDO exists = imageMapper.selectById(reqVO.getId());
        if (exists == null) {
            throw exception(IMAGE_NOT_EXISTS);
        }
        if (reqVO.getGroupId() != null) {
            validateGroupExists(reqVO.getGroupId());
        }
        Integer targetType = reqVO.getImageType() == null ? null : validateImageType(reqVO.getImageType());

        ProductImageDO updateObj = new ProductImageDO();
        updateObj.setId(reqVO.getId());
        updateObj.setImageType(targetType);
        updateObj.setGroupId(reqVO.getGroupId());
        updateObj.setSort(reqVO.getSort());

        boolean wasMain = Objects.equals(exists.getImageType(), ProductImageDO.TYPE_MAIN);
        boolean becameMain = targetType != null && targetType == ProductImageDO.TYPE_MAIN && !wasMain;
        boolean demoted = wasMain && targetType != null && targetType != ProductImageDO.TYPE_MAIN;

        if (becameMain) {
            demoteMainImages(exists.getProductId(), exists.getId());
            imageMapper.updateById(updateObj);
            syncProductMainImage(exists.getProductId(), exists.getUrl());
            return;
        }
        if (demoted) {
            // 把唯一一张主图改成场景图，会让列表页的缩略图指向一张「不是主图」的图，
            // 且图片表里再没有 image_type=1 的记录 —— 这条不变式就断了。
            // 还有别的图就把排序最前的一张顶上来，没有就明确拒绝。
            List<ProductImageDO> others = new ArrayList<>();
            for (ProductImageDO img : imageMapper.selectListByProductId(exists.getProductId())) {
                if (!Objects.equals(img.getId(), exists.getId())) {
                    others.add(img);
                }
            }
            if (others.isEmpty()) {
                throw exception(IMAGE_ONLY_ONE_CANNOT_DEMOTE);
            }
            imageMapper.updateById(updateObj);
            ProductImageDO next = others.get(0);
            ProductImageDO promote = new ProductImageDO();
            promote.setId(next.getId());
            promote.setImageType(ProductImageDO.TYPE_MAIN);
            imageMapper.updateById(promote);
            syncProductMainImage(exists.getProductId(), next.getUrl());
            return;
        }
        imageMapper.updateById(updateObj);
    }

    /**
     * 删除图片
     *
     * 删的是主图时要顺手处理「主图空缺」：
     * 还有别的图就把排序最前的一张顶上，一张不剩才清空 prd_product.image_url。
     * 不处理的话，列表页会留着一个指向已删图片的坏链。
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteImage(Long id) {
        ProductImageDO exists = imageMapper.selectById(id);
        if (exists == null) {
            throw exception(IMAGE_NOT_EXISTS);
        }
        imageMapper.deleteById(id);
        if (!Objects.equals(exists.getImageType(), ProductImageDO.TYPE_MAIN)) {
            return;
        }
        List<ProductImageDO> remain = imageMapper.selectListByProductId(exists.getProductId());
        if (remain.isEmpty()) {
            clearProductMainImage(exists.getProductId());
            return;
        }
        ProductImageDO next = remain.get(0);
        ProductImageDO updateObj = new ProductImageDO();
        updateObj.setId(next.getId());
        updateObj.setImageType(ProductImageDO.TYPE_MAIN);
        imageMapper.updateById(updateObj);
        syncProductMainImage(exists.getProductId(), next.getUrl());
    }

    /**
     * 设为主图（最关键的一个接口）
     *
     * 三步必须在一个事务里：
     *   1. 旧主图降级成「其他」；
     *   2. 新图升成主图；
     *   3. prd_product.image_url 改成新图的地址。
     * 少任何一步，列表页的缩略图和图片管理里的「主图」角标就会指向两张不同的图。
     */
    @Transactional(rollbackFor = Exception.class)
    public void setMain(ProductImageSetMainReqVO reqVO) {
        ProductImageDO image = imageMapper.selectById(reqVO.getImageId());
        if (image == null) {
            throw exception(IMAGE_NOT_EXISTS);
        }
        if (reqVO.getProductId() != null && !Objects.equals(reqVO.getProductId(), image.getProductId())) {
            throw exception(IMAGE_NOT_BELONG_PRODUCT);
        }
        if (Objects.equals(image.getImageType(), ProductImageDO.TYPE_MAIN)) {
            // 幂等：已经是主图时只补一次 image_url，重复点击不应该报错
            syncProductMainImage(image.getProductId(), image.getUrl());
            return;
        }
        demoteMainImages(image.getProductId(), image.getId());

        ProductImageDO updateObj = new ProductImageDO();
        updateObj.setId(image.getId());
        updateObj.setImageType(ProductImageDO.TYPE_MAIN);
        imageMapper.updateById(updateObj);
        syncProductMainImage(image.getProductId(), image.getUrl());
    }

    /**
     * 批量挂图（前端多选上传 / 手工填多个地址）
     *
     * @return 新插入的图片 id 列表，顺序与传入的 urls 一致
     */
    @Transactional(rollbackFor = Exception.class)
    public List<Long> batchCreate(ProductImageBatchCreateReqVO reqVO) {
        ProductDO product = validateProduct(reqVO.getProductId());
        if (reqVO.getUrls() == null || reqVO.getUrls().isEmpty()) {
            throw exception(IMAGE_BATCH_EMPTY);
        }
        if (reqVO.getGroupId() != null) {
            validateGroupExists(reqVO.getGroupId());
        }
        Integer presetType = reqVO.getImageType() == null ? null : validateImageType(reqVO.getImageType());

        // 去重但保留顺序：客户给的顺序就是他排好的顺序，不要用 HashSet 打乱
        Set<String> urls = new LinkedHashSet<>();
        for (String raw : reqVO.getUrls()) {
            String url = normalizeUrl(raw);
            if (!urls.add(url)) {
                continue;
            }
        }
        if (urls.isEmpty()) {
            throw exception(IMAGE_BATCH_EMPTY);
        }

        boolean hasMain = imageMapper.selectMainByProductId(product.getId()) != null;
        int sortStart = nextImageSort(product.getId());
        List<ProductImageDO> images = new ArrayList<>(urls.size());
        int i = 0;
        String mainUrl = null;
        for (String url : urls) {
            ProductImageDO image = new ProductImageDO();
            image.setProductId(product.getId());
            image.setUrl(url);
            // 第一张当主图：产品还没有主图时强制（否则列表页没缩略图），
            // 已经有主图时按传进来的类型走，绝不悄悄把别人的主图换掉
            if (!hasMain && i == 0) {
                image.setImageType(ProductImageDO.TYPE_MAIN);
                mainUrl = url;
            } else {
                image.setImageType(presetType == null ? ProductImageDO.TYPE_OTHER : presetType);
            }
            image.setGroupId(reqVO.getGroupId());
            image.setSort(sortStart + i);
            images.add(image);
            i++;
        }
        imageMapper.insertBatch(images, 200);

        if (mainUrl != null) {
            syncProductMainImage(product, mainUrl);
        }
        List<Long> ids = new ArrayList<>(images.size());
        images.forEach(img -> ids.add(img.getId()));
        return ids;
    }

    /** 拖拽排序后一次性提交 */
    @Transactional(rollbackFor = Exception.class)
    public void updateSort(List<ProductImageSortReqVO> list) {
        if (list == null || list.isEmpty()) {
            return;
        }
        List<ProductImageDO> updates = new ArrayList<>(list.size());
        for (ProductImageSortReqVO item : list) {
            // 前端传的是整个数组，个别项为空时跳过就好，不要为了一个空元素让整次拖拽白拖
            if (item == null || item.getId() == null || item.getSort() == null) {
                continue;
            }
            ProductImageDO updateObj = new ProductImageDO();
            updateObj.setId(item.getId());
            updateObj.setSort(item.getSort());
            updates.add(updateObj);
        }
        if (updates.isEmpty()) {
            return;
        }
        imageMapper.updateBatch(updates, 200);
    }

    // ==================== 供导入使用 ====================

    /**
     * 导入时按产品批量写图（不校验产品是否存在 —— 产品刚在同一个事务里插入）
     *
     * 与 batchCreate 的区别，全是「明天导 12,102 条 SKU 不能因为一条脏数据整批失败」：
     *   1. 单条 URL 非法（不是 http、超长、空）只跳过并记日志，不抛异常 ——
     *      抛了会让这一批 500 行整体回滚，客户要找出是哪一行的问题才能继续；
     *   2. 不去逐条查「是否已存在」：导入只在产品新建时写图，且调用方已保证
     *      「该产品一张图都没有」，逐条查会变成 6 万次查询；
     *   3. 单个产品的图数封顶 20 张。
     *
     * @param groupId 图片分组 id，来自「产品组」列（resolveGroupIds 解析），可空
     */
    @Transactional(rollbackFor = Exception.class)
    public void saveImportImages(Long productId, List<String> urls, Long groupId) {
        if (productId == null || urls == null || urls.isEmpty()) {
            return;
        }
        Set<String> cleaned = new LinkedHashSet<>();
        for (String raw : urls) {
            if (raw == null || raw.isBlank()) {
                continue;
            }
            String url = raw.trim();
            if (url.length() > 500 || !isHttpUrl(url)) {
                log.warn("[saveImportImages][产品 {} 的图片地址不合法，已跳过：{}]", productId, abbreviate(url));
                continue;
            }
            cleaned.add(url);
            if (cleaned.size() >= MAX_IMAGES_PER_PRODUCT) {
                log.warn("[saveImportImages][产品 {} 的图片超过 {} 张，多余的已忽略]", productId, MAX_IMAGES_PER_PRODUCT);
                break;
            }
        }
        if (cleaned.isEmpty()) {
            return;
        }

        List<ProductImageDO> images = new ArrayList<>(cleaned.size());
        int i = 0;
        for (String url : cleaned) {
            ProductImageDO image = new ProductImageDO();
            image.setProductId(productId);
            image.setUrl(url);
            // 第一个是主图，其余落「其他」；与 ProductImportService 写进 image_url 的那张一致
            image.setImageType(i == 0 ? ProductImageDO.TYPE_MAIN : ProductImageDO.TYPE_OTHER);
            image.setSort(i + 1);
            image.setGroupId(groupId);
            images.add(image);
            i++;
        }
        imageMapper.insertBatch(images, 200);
        log.debug("[saveImportImages][产品 {} 写入 {} 张图]", productId, images.size());
    }

    /**
     * 这些产品里哪些已经有图了（导入更新时用来「已有图就跳过」）
     *
     * 分片查：一次 IN 一万个 id 会拼出超长 SQL，PG 也会退化成全表扫。
     */
    public Set<Long> getProductIdsWithImage(Collection<Long> productIds) {
        Set<Long> result = new HashSet<>();
        if (productIds == null || productIds.isEmpty()) {
            return result;
        }
        List<Long> all = new ArrayList<>(productIds);
        for (int from = 0; from < all.size(); from += PRODUCT_CHUNK) {
            List<Long> chunk = all.subList(from, Math.min(from + PRODUCT_CHUNK, all.size()));
            imageMapper.selectListByProductIds(chunk).forEach(img -> result.add(img.getProductId()));
        }
        return result;
    }

    /**
     * 把「产品组」列里的分组名批量解析成 group_id，缺的分组自动创建（顶级组）
     *
     * 为什么在批次循环之前一次性做（而不是边写边建）：
     *   1. 12000 行里只有几十个分组名，一次性解析避免逐行查库；
     *   2. 自动建的组必须「同名复用」，边写边建很容易在几百个批次里反复建同名组
     *      （唯一索引会拦，但整批就回滚了）；
     *   3. 建组放在独立事务里提交，后面某一批日志写失败回滚时，不会留下
     *      「缓存里有 id、库里没有这条分组」的悬空引用。
     *
     * @param names 导入文件里出现的分组名（可重复、可空）
     * @return 分组名 → 分组 id；同名分组的取值优先顶级组
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Long> resolveGroupIds(Collection<String> names) {
        Map<String, Long> result = new HashMap<>();
        if (names == null || names.isEmpty()) {
            return result;
        }

        List<ProductImageGroupDO> all = groupMapper.selectListAllOrdered();
        int maxSort = 0;
        // 两轮 putIfAbsent：先顶级组、再子组。同名时优先挂到顶级组，
        // 否则客户建了两个「智能照明」（一个顶级一个子级）时，导入的图会随机散到两边
        for (ProductImageGroupDO g : all) {
            if (normalizeParentId(g.getParentId()) == 0L) {
                result.putIfAbsent(g.getName(), g.getId());
                if (g.getSort() != null) {
                    maxSort = Math.max(maxSort, g.getSort());
                }
            }
        }
        for (ProductImageGroupDO g : all) {
            result.putIfAbsent(g.getName(), g.getId());
        }

        int created = 0;
        for (String raw : names) {
            if (raw == null || raw.isBlank()) {
                continue;
            }
            String name = raw.trim();
            if (name.length() > GROUP_NAME_MAX) {
                // 分组名超长是客户数据问题，截断比让整批导入失败好；日志里留原值方便排查
                log.warn("[resolveGroupIds][分组名超过 {} 字，已截断：{}]", GROUP_NAME_MAX, abbreviate(name));
                name = name.substring(0, GROUP_NAME_MAX);
            }
            if (result.containsKey(name)) {
                continue;
            }
            ProductImageGroupDO group = new ProductImageGroupDO();
            group.setName(name);
            group.setParentId(ProductImageGroupDO.ROOT_PARENT_ID);
            group.setSort(++maxSort);
            group.setRemark("产品导入时自动创建");
            groupMapper.insert(group);
            result.put(name, group.getId());
            created++;
        }
        if (created > 0) {
            log.info("[resolveGroupIds][导入自动创建 {} 个图片分组，累计可用分组 {} 个]", created, result.size());
        }
        return result;
    }

    /**
     * 按产品批量删图（产品被删除时级联）
     *
     * 用逻辑删除而不是物理删除：和产品一致，误删产品后还能从库里捞回来。
     * 分片删是因为 deleteProductList 可能一次传上千个 id，拼出的 IN 列表太长。
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteByProductIds(Collection<Long> productIds) {
        if (productIds == null || productIds.isEmpty()) {
            return;
        }
        List<Long> all = new ArrayList<>(productIds);
        for (int from = 0; from < all.size(); from += PRODUCT_CHUNK) {
            List<Long> chunk = all.subList(from, Math.min(from + PRODUCT_CHUNK, all.size()));
            imageMapper.delete(new LambdaQueryWrapperX<ProductImageDO>()
                    .in(ProductImageDO::getProductId, chunk));
        }
    }

    // ==================== 私有工具 ====================

    private ProductDO validateProduct(Long productId) {
        ProductDO product = productId == null ? null : productMapper.selectById(productId);
        if (product == null) {
            throw exception(IMAGE_PRODUCT_NOT_EXISTS);
        }
        return product;
    }

    private void validateGroupExists(Long groupId) {
        if (groupMapper.selectById(groupId) == null) {
            throw exception(GROUP_NOT_EXISTS);
        }
    }

    private int validateImageType(Integer imageType) {
        if (imageType == null) {
            return ProductImageDO.TYPE_OTHER;
        }
        if (!TYPE_NAMES.containsKey(imageType)) {
            throw exception(IMAGE_TYPE_INVALID);
        }
        return imageType;
    }

    /** URL 归一化：去空白 + 必须是 http(s) + 长度不超过列宽 */
    private String normalizeUrl(String raw) {
        String url = raw == null ? "" : raw.trim();
        if (url.isEmpty() || url.length() > 500 || !isHttpUrl(url)) {
            throw exception(IMAGE_URL_INVALID);
        }
        return url;
    }

    private static boolean isHttpUrl(String url) {
        String lower = url.toLowerCase();
        return lower.startsWith("http://") || lower.startsWith("https://");
    }

    private int nextImageSort(Long productId) {
        Integer max = imageMapper.selectMaxSortByProductId(productId);
        return max == null ? 1 : max + 1;
    }

    /** 把旧主图降级成「其他」，excludeId 用于「自己已经是主图」时不误伤自己 */
    private void demoteMainImages(Long productId, Long excludeId) {
        imageMapper.update(null, new LambdaUpdateWrapper<ProductImageDO>()
                .set(ProductImageDO::getImageType, ProductImageDO.TYPE_OTHER)
                .eq(ProductImageDO::getProductId, productId)
                .eq(ProductImageDO::getImageType, ProductImageDO.TYPE_MAIN)
                .ne(excludeId != null, ProductImageDO::getId, excludeId));
    }

    /** 同步 prd_product.image_url（只更新这一个字段，不碰价格等其它列） */
    private void syncProductMainImage(ProductDO product, String url) {
        if (product == null || Objects.equals(product.getImageUrl(), url)) {
            return;
        }
        // 用 update wrapper 而不是 updateById：updateById 会忽略 null，
        // 而「清空主图」正是要把 image_url 置空的情况（见 clearProductMainImage）
        productMapper.update(null, new LambdaUpdateWrapper<ProductDO>()
                .set(ProductDO::getImageUrl, url)
                .eq(ProductDO::getId, product.getId()));
        product.setImageUrl(url);
    }

    private void syncProductMainImage(Long productId, String url) {
        ProductDO product = productMapper.selectById(productId);
        if (product == null) {
            log.warn("[syncProductMainImage][产品 {} 不存在，跳过 image_url 同步]", productId);
            return;
        }
        syncProductMainImage(product, url);
    }

    /** 产品一张图都不剩了：把快速字段也清掉，避免列表页显示坏链 */
    private void clearProductMainImage(Long productId) {
        productMapper.update(null, new LambdaUpdateWrapper<ProductDO>()
                .set(ProductDO::getImageUrl, null)
                .eq(ProductDO::getId, productId));
    }

    private static String abbreviate(String s) {
        return s.length() <= 60 ? s : s.substring(0, 60) + "…";
    }
}
