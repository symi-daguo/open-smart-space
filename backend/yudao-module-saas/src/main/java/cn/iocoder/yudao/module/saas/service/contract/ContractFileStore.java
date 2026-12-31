/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.contract;

import cn.iocoder.yudao.module.infra.api.file.FileApi;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.infra.dal.mysql.file.FileMapper;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.EleContractErrorCode.CONTRACT_FILE_MISSING;

/**
 * 合同文件的存取（复用 infra 的文件存储，不另起一套）
 *
 * <h3>为什么不自己写磁盘</h3>
 * 项目里文件存储已经有一套完整实现：{@code infra_file_config} 支持本地 / 七牛 / 阿里云 OSS /
 * MinIO / S3 五种存储器，{@code /infra/file/upload} 带类型校验与租户隔离，前端
 * {@code uploadContractAsset} 已经在用它上传印章图和签名图。
 * 合同 PDF 若自己写 {@code ~/upload}，就会出现「图片在 OSS、合同在本地盘」的分裂：
 * 换机器后合同全丢，而图片还在 —— 备份策略根本无法统一。
 *
 * <h3>为什么要读回来</h3>
 * 模板 PDF 在「上传」时只解析了一次页数，真正填充是在「生成 PDF」时：
 * 那时手里只有一个 URL（{@code ele_contract_template.pdf_url}），必须能取回字节。
 * 所以这里把「写」交给 {@link FileApi}、「读」靠 infra_file 的 url → configId + path 反查。
 */
@Slf4j
@Component
public class ContractFileStore {

    /** 合同相关文件统一落这个目录，便于运维按目录做生命周期与备份 */
    private static final String DIRECTORY = "contract";

    @Resource
    private FileApi infraFileApi;
    @Resource
    private FileService infraFileService;
    @Resource
    private FileMapper infraFileMapper;

    /** 存 PDF，返回可访问 URL */
    public String storePdf(byte[] content, String fileName) {
        return infraFileApi.createFile(content, withSuffix(fileName, ".pdf"), DIRECTORY, "application/pdf");
    }

    /**
     * 存图片（印章 / 手写签名），返回可访问 URL
     *
     * type 传 null：infra 会用 Tika 按内容探测，比自己声明更准
     * （自己声明 png 而内容其实是 jpg 时，infra 的校验会直接拒绝）。
     */
    public String storeImage(byte[] content, String fileName) {
        return infraFileApi.createFile(content, fileName, DIRECTORY, null);
    }

    /**
     * 按 URL 读回文件字节
     *
     * 读不到一律抛业务异常而不是返回 null：调用方（填充模板 / 盖章）拿到 null
     * 只会在 PDFBox 里炸出一个看不懂的 IOException，错误码提前给出来更省事。
     */
    public byte[] read(String url) {
        if (!StringUtils.hasText(url)) {
            throw exception(CONTRACT_FILE_MISSING, "地址为空");
        }
        FileDO file = infraFileMapper.selectByUrl(url);
        if (file == null) {
            log.warn("[read][url({}) 在 infra_file 中不存在]", url);
            throw exception(CONTRACT_FILE_MISSING, url);
        }
        byte[] content;
        try {
            content = infraFileService.getFileContent(file.getConfigId(), file.getPath());
        } catch (Exception e) {
            log.error("[read][读取文件失败 url({}) configId({}) path({})]",
                    url, file.getConfigId(), file.getPath(), e);
            throw exception(CONTRACT_FILE_MISSING, url);
        }
        if (content == null || content.length == 0) {
            throw exception(CONTRACT_FILE_MISSING, url);
        }
        return content;
    }

    private static String withSuffix(String fileName, String suffix) {
        if (!StringUtils.hasText(fileName)) {
            return "contract" + suffix;
        }
        return fileName.toLowerCase().endsWith(suffix) ? fileName : fileName + suffix;
    }

}
