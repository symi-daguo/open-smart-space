# PDF 中文字体

## 为什么必须放在这里

电子合同「生成 PDF」要用中文，而 PDFBox 嵌入中文必须走 `PDType0Font.load()`。
**这个 API 只支持 TrueType 轮廓的字体（.ttf）**，遇到 `.otf`（CFF/CFF2 轮廓）直接抛：

```
True Type fonts using CFF outlines are not supported
```

之前这里放的是 `NotoSansSC-Regular.otf`，等于「生成 PDF」从来没成功过（0.1.64 修）。

## 当前使用的字体

| 项 | 值 |
| --- | --- |
| 字体 | **Noto Sans SC**（Google / Adobe 思源黑体同源） |
| 文件 | `NotoSansSC-Regular.ttf`（17 MB） |
| 来源 | `https://github.com/googlefonts/noto-cjk` → `Sans/Variable/TTF/Subset/NotoSansSC-VF.ttf` |
| 许可 | **SIL Open Font License 1.1**（见同目录 `OFL.txt`） |
| SHA-256 | `d68bafcb48a2707749396aa12bbbd833cb70401f3a9a689fd2902c7e0d295964` |
| 校验命令 | `shasum -a 256 NotoSansSC-Regular.ttf` |

## 商用合法性

OFL 1.1 明确允许：**使用、修改、分发、嵌入到文档/软件中**，包括商业用途。
唯二限制是：不得单独售卖字体本身；修改后需沿用 OFL 并改名。
随本项目一起分发 `OFL.txt` 即满足许可要求。

> 早前临时用过 macOS 的 `Arial Unicode.ttf` 做验证，那是 Apple/Monotype 版权字体，
> **不可分发**，已替换为上面的 OFL 字体（0.1.65）。

## 换字体的注意事项

1. **必须 `.ttf`**（TrueType 轮廓）。`.otf` / `.ttc` 都不行。
2. 换完跑 `python3 scripts/verify-contract.py`，27 项里「生成合同 PDF 成功」必须绿。
3. 也可以不打进 jar：配置 `yudao.contract.pdf-font-path` 指向外部字体文件，
   适合部署方想自己控制字体来源的场景（外部读不到会自动回退到这里的文件）。
