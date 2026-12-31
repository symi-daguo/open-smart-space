/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.kb;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.saas.controller.admin.kb.vo.KbEmbeddingConfigRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.kb.vo.KbEmbeddingConfigSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.kb.KbEmbeddingConfigDO;
import cn.iocoder.yudao.module.saas.dal.mysql.kb.KbEmbeddingConfigMapper;
import cn.iocoder.yudao.module.saas.framework.kb.config.KbProperties;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.KB_EMBEDDING_DIM_MISMATCH;

/**
 * embedding 服务配置的读写与自检
 *
 * <h3>为什么新建时直接 upsert 而不是「先查再 insert」那么简单</h3>
 * 唯一索引 uk_kb_embedding_tenant 是 (tenant_id)，一个租户只能有一行。
 * 前端页面进来是「一条表单」，用户点保存时并不知道这是第一次还是第 N 次，
 * 所以后端必须自己判断：查到就 update、查不到才 insert。
 * 反过来「先 insert，撞索引再 update」会在并发保存时抛一个用户看不懂的约束冲突。
 *
 * <h3>为什么 test 和 check 是两个方法</h3>
 *   test  = 用户点「测试连接」：真发一次最小请求，要等网络（可能 1~30 秒）；
 *   check = 内置引擎在「问答/建库前」的自检：只看配置是否可用，不发网络请求。
 * 后者如果用 test，用户每问一句都要多等一次 embedding 往返。
 */
@Slf4j
@Service
public class KbEmbeddingConfigService {

    /**
     * 库表 kb_chunk.embedding 是 vector(1536)，配置里的维度必须与它一致。
     *
     * <p>为什么是引用 KbEmbeddingClient 的常量而不是自己写一个数：
     * 这里原来各自写死 1024，改列维度时只改了 KbEmbeddingClient，
     * 结果这一处还在拦「配置 1024，实际 1536」，保存配置直接失败。
     * 维度的唯一真相源放 KbEmbeddingClient（它离写入点最近）。
     */
    private static final int REQUIRED_DIMENSIONS = KbEmbeddingClient.COLUMN_DIMENSIONS;

    /** 单次请求上限（DashScope 的硬限制），配置调大也不会变快，只会整批失败 */
    private static final int MAX_BATCH_SIZE = 10;

    private static final String DEFAULT_PROVIDER = "qwen";
    private static final String DEFAULT_BASE_URL = "https://dashscope.aliyuncs.com/compatible-mode/v1";
    private static final String DEFAULT_MODEL = "text-embedding-v4";

    @Resource
    private KbEmbeddingConfigMapper kbEmbeddingConfigMapper;

    @Resource
    private KbEmbeddingClient kbEmbeddingClient;

    @Resource
    private KbProperties kbProperties;

    // ==================== 读 ====================

    /**
     * 取当前租户的配置
     *
     * 没配过时返回一个「带默认值、id 为空」的对象，而不是 null：
     * 前端设置页拿 null 会直接白屏或渲染出一堆 undefined，比空对象难排查得多；
     * 带默认值还能让用户只填一个 Key 就能保存（地址/模型/维度都有合理缺省）。
     */
    public KbEmbeddingConfigRespVO getConfig() {
        KbEmbeddingConfigDO config = kbEmbeddingConfigMapper.selectByTenantId(tenantId());
        return config == null ? defaultRespVO() : toRespVO(config);
    }

    private KbEmbeddingConfigRespVO defaultRespVO() {
        KbEmbeddingConfigRespVO vo = new KbEmbeddingConfigRespVO();
        vo.setProvider(DEFAULT_PROVIDER);
        vo.setBaseUrl(DEFAULT_BASE_URL);
        vo.setModel(StrUtil.blankToDefault(kbProperties.getEmbedding().getModel(), DEFAULT_MODEL));
        vo.setDimensions(REQUIRED_DIMENSIONS);
        vo.setBatchSize(Math.min(valueOr(kbProperties.getEmbedding().getBatchSize(), MAX_BATCH_SIZE), MAX_BATCH_SIZE));
        vo.setEnabled(1);
        vo.setHasApiKey(false);
        vo.setApiKeyMasked("");
        // 未配置过任何行：语义检索不可用，当前走关键词模式
        vo.setReady(false);
        return vo;
    }

    // ==================== 写 ====================

    /**
     * 保存（upsert）
     *
     * apiKey 传空 = 不改动：页面拿回来的是掩码，用户只改模型名时提交的必然是空串，
     * 无条件覆盖会把 Key 清空 —— 之后所有上传都报「未配置」，而且没人知道是自己改模型引起的。
     */
    public void save(KbEmbeddingConfigSaveReqVO reqVO) {
        Long tenantId = tenantId();
        Integer dimensions = reqVO.getDimensions();
        if (dimensions != null && dimensions != REQUIRED_DIMENSIONS) {
            // 不拦的话：保存成功、上传时 PG 报 "expected 1024 dimensions"，用户完全联想不到是这里填错了
            throw exception(KB_EMBEDDING_DIM_MISMATCH, REQUIRED_DIMENSIONS, dimensions);
        }

        KbEmbeddingConfigDO exists = kbEmbeddingConfigMapper.selectByTenantId(tenantId);
        KbEmbeddingConfigDO entity = exists == null ? new KbEmbeddingConfigDO() : exists;
        if (exists == null) {
            // 表无自增序列，雪花必须显式给
            entity.setId(IdWorker.getId());
            entity.setTenantId(tenantId);
            entity.setProvider(DEFAULT_PROVIDER);
        }

        if (StrUtil.isNotBlank(reqVO.getProvider())) {
            entity.setProvider(reqVO.getProvider().strip());
        }
        entity.setBaseUrl(StrUtil.blankToDefault(StrUtil.trim(reqVO.getBaseUrl()), DEFAULT_BASE_URL).replaceAll("/+$", ""));
        entity.setModel(StrUtil.blankToDefault(StrUtil.trim(reqVO.getModel()), DEFAULT_MODEL));
        entity.setDimensions(REQUIRED_DIMENSIONS);
        // 硬钳到 10：前端表单 max=10 只是提示，脚本直接调接口传 100 也能进来。
        // DashScope 超过 10 不是变慢，是整批 400 —— 所以这里钳住而不是报错，日志留痕。
        int requestedBatch = valueOr(reqVO.getBatchSize(), MAX_BATCH_SIZE);
        if (requestedBatch > MAX_BATCH_SIZE) {
            log.warn("[save][tenantId({}) batchSize({}) 超过上限，已按 {} 保存]", tenantId, requestedBatch, MAX_BATCH_SIZE);
        }
        entity.setBatchSize(Math.min(requestedBatch, MAX_BATCH_SIZE));
        // 接口层与库里都是 Integer（1/0），前端 el-switch 绑 :active-value="1"
        entity.setEnabled(reqVO.getEnabled() == null ? 1 : reqVO.getEnabled());
        if (reqVO.getRemark() != null) {
            entity.setRemark(reqVO.getRemark());
        }
        if (StrUtil.isNotBlank(reqVO.getApiKey())) {
            entity.setApiKey(reqVO.getApiKey().strip());
        } else if (exists == null) {
            // 新建时允许留空（本地部署的 embedding 服务不校验 Key），但不能是 null
            entity.setApiKey("");
        }

        if (exists == null) {
            kbEmbeddingConfigMapper.insert(entity);
        } else {
            kbEmbeddingConfigMapper.updateById(entity);
        }
        log.info("[save][tenantId({}) provider({}) model({}) dims({}) keyConfigured({})]",
                tenantId, entity.getProvider(), entity.getModel(), entity.getDimensions(),
                StrUtil.isNotBlank(entity.getApiKey()));
    }

    // ==================== 自检 ====================

    /**
     * 测试连接（会真的发一次请求）
     *
     * 返回值永远是「人话结论」，不抛业务异常：
     * 这个按钮的作用就是「告诉我通不通」，用异常表达失败会让前端把它当成系统故障弹红条，
     * 用户看不到具体原因。（WeKnora 的 testConnection 把失败也包成 code=0 是既有 bug，
     * 这里不复制 —— 失败时结论串里明确写「连接失败：…」，前端照常展示这句即可。）
     */
    public String test() {
        Long tenantId = tenantId();
        KbEmbeddingConfigDO config = kbEmbeddingConfigMapper.selectByTenantId(tenantId);
        if (config == null) {
            return "未配置 embedding 服务，请先保存配置后再测试";
        }
        if (!Integer.valueOf(1).equals(config.getEnabled())) {
            return "embedding 服务已停用，请先启用再测试";
        }
        try {
            // querySide=true：连通用意是「能不能拿来搜」，按查询语义测更贴近真实调用
            float[] vector = kbEmbeddingClient.embed(tenantId, "连接测试", true);
            if (vector == null) {
                return "连接失败：服务返回空向量";
            }
            return "连接正常，向量维度 " + vector.length;
        } catch (Exception e) {
            log.warn("[test][tenantId({}) 测试失败: {}]", tenantId, e.getMessage());
            return "连接失败：" + message(e);
        }
    }

    /**
     * 配置是否就绪（不发网络请求，不抛异常）
     *
     * 判定条件与库表向量列对齐：配置行存在、已启用、维度等于 {@link KbEmbeddingClient#COLUMN_DIMENSIONS}。
     * 索引/检索侧据此决定「走向量通道」还是「降级关键词模式」：
     * 返回 false 时系统仍可建库、可问答，只是分块不写向量、检索走词级匹配。
     *
     * @param tenantId 可空；为空时取当前租户上下文（上下文也缺失时按未就绪处理）
     */
    public boolean isReady(Long tenantId) {
        KbEmbeddingConfigDO config = kbEmbeddingConfigMapper.selectByTenantId(resolveTenantId(tenantId));
        if (config == null) {
            return false;
        }
        if (!Integer.valueOf(1).equals(config.getEnabled())) {
            return false;
        }
        Integer dims = config.getDimensions();
        return dims != null && dims == REQUIRED_DIMENSIONS;
    }

    /**
     * 配置自检文案（不发网络请求）
     *
     * v1.0.8 起为非阻塞提示：未配置/停用/维度不符都不再阻断建库与问答，
     * 系统自动落到关键词检索模式；文案只说明「当前走哪种模式、怎么切回向量」。
     */
    public String check(Long tenantId) {
        KbEmbeddingConfigDO config = kbEmbeddingConfigMapper.selectByTenantId(resolveTenantId(tenantId));
        if (config == null) {
            return "未配置 embedding 服务：当前为关键词检索模式（语义检索未启用），可先在「知识库设置」配置";
        }
        if (!Integer.valueOf(1).equals(config.getEnabled())) {
            return "embedding 服务已停用：当前为关键词检索模式（语义检索未启用），可先在「知识库设置」启用";
        }
        Integer dims = config.getDimensions();
        if (dims == null || dims != REQUIRED_DIMENSIONS) {
            return "向量维度为 " + dims + "，与库表 vector(" + REQUIRED_DIMENSIONS + ") 不一致，当前走关键词模式，"
                    + "请改成 " + REQUIRED_DIMENSIONS + " 后重建索引";
        }
        return "内置引擎就绪，向量维度 " + dims + "，模型 " + config.getModel();
    }

    // ==================== 工具 ====================

    private KbEmbeddingConfigRespVO toRespVO(KbEmbeddingConfigDO config) {
        KbEmbeddingConfigRespVO vo = new KbEmbeddingConfigRespVO();
        vo.setId(config.getId());
        vo.setProvider(StrUtil.blankToDefault(config.getProvider(), DEFAULT_PROVIDER));
        vo.setBaseUrl(config.getBaseUrl());
        vo.setModel(config.getModel());
        vo.setDimensions(config.getDimensions());
        vo.setBatchSize(config.getBatchSize());
        vo.setEnabled(!Integer.valueOf(0).equals(config.getEnabled()) ? 1 : 0);
        vo.setRemark(config.getRemark());
        vo.setUpdateTime(config.getUpdateTime());
        boolean hasKey = StrUtil.isNotBlank(config.getApiKey());
        vo.setHasApiKey(hasKey);
        vo.setApiKeyMasked(hasKey ? mask(config.getApiKey()) : "");
        vo.setReady(isReady(config.getTenantId()));
        return vo;
    }

    /** 只留尾 4 位：前端只需要判断「配没配」，不需要看清 Key */
    static String mask(String key) {
        if (key == null || key.length() <= 4) {
            return "****";
        }
        return "****" + key.substring(key.length() - 4);
    }

    private static Long tenantId() {
        return TenantContextHolder.getRequiredTenantId();
    }

    /** 入参租户为空时回落当前上下文；上下文也缺失则返回 null，由查询侧按未配置处理 */
    private static Long resolveTenantId(Long tenantId) {
        return tenantId != null ? tenantId : TenantContextHolder.getTenantId();
    }

    private static int valueOr(Integer value, int defaultValue) {
        return value == null || value <= 0 ? defaultValue : value;
    }

    private static String message(Throwable e) {
        Throwable t = e;
        while (t.getCause() != null && t.getCause() != t) {
            t = t.getCause();
        }
        return StrUtil.blankToDefault(t.getMessage(), t.getClass().getSimpleName());
    }
}
