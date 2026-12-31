/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.framework.kb.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 内置知识库的运行参数（切块 / 检索 / embedding 兜底配置）
 *
 * 解决什么问题：切块大小、topK、相似度阈值这些数一旦写死在代码里，
 * 换一份文档类型（产品手册 vs 安装规范）就得改代码重新发版；
 * 放到配置里，现场调参不用编译。
 *
 * 为什么 embedding 的地址 / Key / 模型同时有「yaml 默认值」和「库里的
 * kb_embedding_config」两份：
 *   库里那份是租户可改的（每租户自己的 Key、自己的模型），yaml 这份是
 *   「租户还没配」时的兜底，也是运维侧统一换供应商时的默认值。
 *   优先级：kb_embedding_config（且 enabled=1）> 这里的 yaml 默认值。
 *   Key 只放 yaml 时属于「全平台共用一个 Key」，多租户场景要谨慎，
 *   正式环境应该每个租户在设置页填自己的。
 *
 * 配置示例（application.yaml）：
 * <pre>
 * saas:
 *   kb:
 *     chunk:
 *       target-size: 450
 *       max-size: 800
 *       min-size: 80
 *       overlap: 70
 *     retrieve:
 *       top-k: 5
 *       threshold: 0.35
 *       neighbor-expand: 1
 *     embedding:
 *       provider: qwen
 *       base-url: https://dashscope.aliyuncs.com/compatible-mode/v1
 *       model: text-embedding-v4
 *       dimensions: 1536
 *       batch-size: 10
 *       timeout-seconds: 30
 * </pre>
 */
@Data
@Component
@ConfigurationProperties(prefix = "saas.kb")
public class KbProperties {

    /** 切块参数 */
    private Chunk chunk = new Chunk();

    /** 检索参数 */
    private Retrieve retrieve = new Retrieve();

    /** embedding 兜底配置（库里没配时用） */
    private Embedding embedding = new Embedding();

    /**
     * 切块参数
     *
     * 目标是「一块刚好讲完一件事」：太小会丢上下文（答案里出现半句话），
     * 太大会把无关内容一起塞进 context（稀释注意力、烧 token）。
     */
    @Data
    public static class Chunk {

        /**
         * 目标块大小（汉字数）。350~500 是中文技术文档的常见甜点区，
         * 取 450 是因为 text-embedding-v4 对 512 token 以内的段落表征最稳。
         */
        private Integer targetSize = 450;

        /**
         * 硬上限。超过就按句子边界强制切断 ——
         * 遇到没有标点的长表格行时不至于把整页塞进一个块。
         */
        private Integer maxSize = 800;

        /**
         * 最小块大小。不足这个长度的尾块并入前一块，
         * 否则会出现「只有一行标题」的块，检索命中后答案里啥也没有。
         */
        private Integer minSize = 80;

        /**
         * 相邻块重叠字符数。**只对被强制切断的长段生效**，
         * 正常按标题/段落切开的块不重叠（重叠会让同一句话被检索两次、白烧 token）。
         */
        private Integer overlap = 70;
    }

    /**
     * 检索参数
     */
    @Data
    public static class Retrieve {

        /**
         * 向量检索取前几条。5 条 ≈ 2000 汉字 ≈ 3k token，
         * 加上系统提示和问题，一次问答的输入在可控范围内。
         */
        private Integer topK = 5;

        /**
         * 余弦相似度阈值（0~1，越大越严格）。
         * 低于它的块不进 context：宁可让模型说「知识库里没有」，
         * 也不要塞一堆不相干的段落让它编。中文技术文档经验值是 0.3~0.4。
         */
        private Double threshold = 0.35;

        /**
         * 命中后向前后各扩几片。1 表示取 chunkIndex±1，
         * 用来补齐「一个步骤被切断在两块里」的情况；0 表示不扩。
         */
        private Integer neighborExpand = 1;
    }

    /**
     * embedding 兜底配置
     */
    @Data
    public static class Embedding {

        /**
         * 供应商标识，决定请求/响应协议：{@code minimax} 走 texts/vectors/type，
         * 其余（默认 {@code qwen}）按 OpenAI 兼容的 input/data 处理。
         *
         * <p>必须有 yaml 这一份：库内配置为空时是唯一的 provider 来源，
         * 少了它兜底分支就分不清该发哪种协议。
         */
        private String provider = "qwen";

        /** 接口基地址（OpenAI 兼容形式，含 /v1） */
        private String baseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1";

        /**
         * 可选：全平台共用的 Key。留空表示必须由租户在设置页填，
         * 不要把这个值提交到仓库里。
         */
        private String apiKey;

        /** 模型名。换模型 = 存量向量全部失效，必须重建索引 */
        private String model = "text-embedding-v4";

        /** 向量维度，必须与 kb_chunk.embedding 的 vector(1536) 一致 */
        private Integer dimensions = 1536;

        /** 单次请求条数。DashScope 上限 10，调大只会整批失败 */
        private Integer batchSize = 10;

        /** 单次请求超时（秒）。向量接口偶发慢，给 30 秒；不要跟对话的 90 秒混用 */
        private Integer timeoutSeconds = 30;
    }
}
