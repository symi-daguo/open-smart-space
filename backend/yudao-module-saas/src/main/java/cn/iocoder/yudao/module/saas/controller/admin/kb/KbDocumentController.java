package cn.iocoder.yudao.module.saas.controller.admin.kb;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.kb.vo.KbDocumentRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.kb.vo.KbImportRespVO;
import cn.iocoder.yudao.module.saas.service.kb.KbDocumentService;
import cn.iocoder.yudao.module.saas.service.kb.KbImportExportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 内置知识库：文档管理
 *
 * 注意这里**没有**「编辑文档内容」的接口：文档是从上传的文件解析出来的派生数据，
 * 改内容应该改源文件后重新上传（或重建索引），提供一个「在线改分块」的入口
 * 会让库里内容和源文件永久不一致，之后重建一次就把手改的内容全冲掉。
 */
@Tag(name = "管理后台 - 知识库文档")
@RestController
@RequestMapping("/saas/kb/doc")
// 与 BrandKbController 同一个开关：模块关闭时整个 /saas/kb/** 不注册，接口直接 404
@ConditionalOnProperty(prefix = "saas.modules.kb", name = "enabled", havingValue = "true")
@Slf4j
public class KbDocumentController {

    @Resource
    private KbDocumentService kbDocumentService;

    @Resource
    private KbImportExportService kbImportExportService;

    @GetMapping("/page")
    @Operation(summary = "获得知识库文档分页")
    @PreAuthorize("@ss.hasPermission('saas:kb:doc:query')")
    public CommonResult<PageResult<KbDocumentRespVO>> getDocPage(
            @RequestParam(value = "pageNo", required = false, defaultValue = "1") Integer pageNo,
            @RequestParam(value = "pageSize", required = false, defaultValue = "10") Integer pageSize,
            @RequestParam(value = "name", required = false) String name,
            @RequestParam(value = "status", required = false) Integer status) {
        return success(kbDocumentService.getDocPage(pageNo, pageSize, name, status));
    }

    @GetMapping("/get")
    @Operation(summary = "获得知识库文档详情")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:kb:doc:query')")
    public CommonResult<KbDocumentRespVO> getDoc(@RequestParam("id") Long id) {
        return success(kbDocumentService.getDoc(id));
    }

    @PostMapping("/upload")
    @Operation(summary = "上传文档并异步建库",
            description = "支持 pdf/docx/doc/txt/md；落库后立即返回，解析与向量化在后台进行，列表页轮询 status 查看进度")
    @PreAuthorize("@ss.hasPermission('saas:kb:doc:upload')")
    public CommonResult<Long> upload(@RequestParam("file") MultipartFile file,
                                     @RequestParam(value = "brandId", required = false) Long brandId,
                                     @RequestParam(value = "name", required = false) String name) {
        return success(kbDocumentService.upload(file, brandId, name));
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除文档", description = "同时清理该文档的全部分块（物理删除）与其存储文件")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:kb:doc:delete')")
    public CommonResult<Boolean> delete(@RequestParam("id") Long id) {
        kbDocumentService.deleteDoc(id);
        return success(true);
    }

    @PostMapping("/rebuild")
    @Operation(summary = "重建索引", description = "先删该文档的全部分块再全量重跑；改了切块参数或换了 embedding 模型后使用")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:kb:doc:rebuild')")
    public CommonResult<Boolean> rebuild(@RequestParam("id") Long id) {
        kbDocumentService.rebuild(id);
        return success(true);
    }

    /**
     * 导出（JSONL / NDJSON）
     *
     * 为什么直接写 HttpServletResponse 而不返回 CommonResult：
     * 这个接口的产物是文件，包一层 {code,data} 会让浏览器把整个 JSON 当附件下载下来后打不开。
     * 数据量大，服务里是边查边写、不整包进内存（见 KbImportExportService.export）。
     */
    @GetMapping("/export")
    @Operation(summary = "导出知识库（JSONL，不含向量）")
    @PreAuthorize("@ss.hasPermission('saas:kb:doc:query')")
    public void export(HttpServletResponse response) throws IOException {
        String fileName = "kb-export-" + LocalDate.now() + ".jsonl";
        response.setContentType("application/x-ndjson");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setHeader("Content-Disposition",
                "attachment; filename*=UTF-8''" + URLEncoder.encode(fileName, StandardCharsets.UTF_8));
        kbImportExportService.export(response.getOutputStream());
    }

    @PostMapping("/import")
    @Operation(summary = "导入知识库（JSONL）",
            description = "分块会重新向量化；同名文档（同租户同品牌）已存在则跳过，不覆盖")
    @PreAuthorize("@ss.hasPermission('saas:kb:doc:upload')")
    public CommonResult<KbImportRespVO> importDocs(@RequestParam("file") MultipartFile file) {
        return success(kbImportExportService.importJsonl(file));
    }
}
