package cn.iocoder.yudao.module.saas.controller.admin.kb;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.saas.controller.admin.kb.vo.KbEmbeddingConfigRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.kb.vo.KbEmbeddingConfigSaveReqVO;
import cn.iocoder.yudao.module.saas.service.kb.KbEmbeddingConfigService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 内置知识库：embedding 服务配置
 *
 * 为什么不复用 agent_llm_config：
 *   那张表是对话模型用的，两处语义冲突 —— ① 对话模型随时可以换，而 embedding 模型一换，
 *   kb_chunk 里已存的向量全部失效（不同模型空间不可比）；② agent_llm_config 的 isDefault
 *   是全局唯一默认，塞一条 embedding 进去会和对话默认模型打架。独立一张每租户一行的表更干净。
 */
@Tag(name = "管理后台 - 知识库 embedding 配置")
@RestController
@RequestMapping("/saas/kb/embedding")
@ConditionalOnProperty(prefix = "saas.modules.kb", name = "enabled", havingValue = "true")
public class KbEmbeddingController {

    @Resource
    private KbEmbeddingConfigService kbEmbeddingConfigService;

    @GetMapping("/get")
    @Operation(summary = "获得 embedding 配置", description = "未配置过时返回带默认值的空对象，不会返回 null")
    @PreAuthorize("@ss.hasPermission('saas:kb:embedding:query')")
    public CommonResult<KbEmbeddingConfigRespVO> getConfig() {
        return success(kbEmbeddingConfigService.getConfig());
    }

    @PutMapping("/save")
    @Operation(summary = "保存 embedding 配置", description = "apiKey 留空表示不修改；向量维度固定 1024")
    @PreAuthorize("@ss.hasPermission('saas:kb:embedding:update')")
    public CommonResult<Boolean> saveConfig(@RequestBody KbEmbeddingConfigSaveReqVO reqVO) {
        kbEmbeddingConfigService.save(reqVO);
        return success(true);
    }

    /**
     * 测试连接
     *
     * 返回的是一句话结论（不抛业务异常）：失败时前端照常展示这句话即可。
     * 用异常表达失败会让前端统一弹「系统异常」，用户反而看不到具体原因。
     */
    @GetMapping("/test")
    @Operation(summary = "测试 embedding 连接", description = "真发一次最小请求；返回中文结论串")
    @PreAuthorize("@ss.hasPermission('saas:kb:embedding:query')")
    public CommonResult<String> testConnection() {
        return success(kbEmbeddingConfigService.test());
    }
}
