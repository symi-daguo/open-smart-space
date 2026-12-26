import { createRequire } from 'node:module';
const require = createRequire(import.meta.url);
import fs from 'node:fs';
import path from 'node:path';

const root = path.dirname(new URL(import.meta.url).pathname);
// 主项目 node_modules 里已有 esbuild（vite 依赖），零安装复用
const esbuild = require(path.join(root, '../node_modules/esbuild'));

const result = await esbuild.build({
  entryPoints: [path.join(root, 'src/main.js')],
  bundle: true,
  minify: true,
  format: 'iife',
  target: ['es2020', 'chrome100', 'safari15'],
  write: false,
  charset: 'utf8',
});

const js = result.outputFiles[0].text;
// 引导脚本：凭 ?token= 拉 smart-space 分享数据，写入 window.__homeplanBoot 后再执行主程序。
// 包在 async IIFE 里，保证 await 完成后主程序（同步 IIFE）才读到 boot。
const bootSource = fs.readFileSync(path.join(root, 'boot.js'), 'utf8');
const css = fs.readFileSync(path.join(root, 'src/styles.css'), 'utf8');
let html = fs.readFileSync(path.join(root, 'index.html'), 'utf8');

// 用函数式替换，避免压缩代码里的 $& / $` 被当作替换模式
html = html
  .replace(/<link rel="stylesheet"[^>]*>/, () => `<style>\n${css}\n</style>`)
  .replace(/<script type="module"[^>]*><\/script>/, () => `<script>\n(async function () {\n${bootSource}\ntry { window.__homeplanBoot = await loadRemoteBoot(); } catch (e) { console.error('[homeplan boot]', e); window.__homeplanBoot = null; }\n${js}\n})();\n</script>`);

// 只写 public/immersive（供主前端 Vite 构建原样拷贝到产物）。
// 不再额外写 dist-prod/immersive：那个目录本机没有对应部署挂载，
// 多写一份只会让「改了源码却没重建」的假交付更难发现。
const outDirs = [
  path.join(root, '../public/immersive')
];
for (const dir of outDirs) {
  fs.mkdirSync(dir, { recursive: true });
  fs.writeFileSync(path.join(dir, 'index.html'), html);
}
const outFile = path.join(outDirs[0], 'index.html');

// 内置演示设备/场景只作为离线兜底；远端模式完全由 token 数据驱动，不再导出 server 元数据。
const kb = (Buffer.byteLength(html) / 1024).toFixed(1);
console.log(`built ${outFile}  (${kb} KB, js ${(js.length / 1024).toFixed(1)} KB)`);
console.log('远端模式：?token= 拉 smart-space 分享数据；无 token 回落到内置演示');
