-- =============================================================================
-- 1.0.7 增量迁移（幂等，可被 deploy/local/up.sh 用 psql -v ON_ERROR_STOP=1 重复执行）
--
-- 本文件只做「补缺」：为新库种子在老库上补齐同一套基础主数据。
-- 所有写入均带 NOT EXISTS / 条件判断，重复执行不产生重复行、不抛半截错误。
--
-- 覆盖项：
--   1) 修复被误删的分组菜单 181 / 193 / 88，并补超管角色(role_id=1)菜单关联
--   2) infra_file_config：内置一条 DB 存储主配置（解除 KB / 附件上传 500）
--   3) ele_contract_template：内置一条启用的标准安装服务合同模板
--   4) crm_aftersale_solution：内置 3 条启用的售后解决方式
--   5) FMS：默认账套 + 币种 + 财务参数 + 账套成员 + 凭证字 + 标准科目（模板/账套两份）
--   6) IoT：中性演示客户 / 项目 / 空间 / 虚拟网关 / 2 台演示设备 / 1 条阈值告警规则
-- =============================================================================

-- -----------------------------------------------------------------------------
-- 1) 分组菜单补回：181 租户管理 / 193 文件管理 / 88 API 日志
--    字段值与 04-seed.sql 原始行保持一致
-- -----------------------------------------------------------------------------
INSERT INTO public.system_menu
  (id, name, permission, type, sort, parent_id, path, icon, component, component_name,
   status, visible, keep_alive, always_show, creator, create_time, updater, update_time, deleted)
SELECT 181, '租户管理', '', 2, 0, 1, 'tenant', 'fa-solid:house-user', NULL, NULL,
       0, true, true, true, '1', '2022-02-20 01:41:13', '1', '2026-08-14 01:49:42', 0
WHERE NOT EXISTS (SELECT 1 FROM public.system_menu WHERE id = 181);

INSERT INTO public.system_menu
  (id, name, permission, type, sort, parent_id, path, icon, component, component_name,
   status, visible, keep_alive, always_show, creator, create_time, updater, update_time, deleted)
SELECT 193, '文件管理', '', 2, 6, 2, 'file', 'ep:files', NULL, '',
       0, true, true, true, '1', '2022-03-16 23:47:40', '1', '2026-08-14 01:49:42', 0
WHERE NOT EXISTS (SELECT 1 FROM public.system_menu WHERE id = 193);

INSERT INTO public.system_menu
  (id, name, permission, type, sort, parent_id, path, icon, component, component_name,
   status, visible, keep_alive, always_show, creator, create_time, updater, update_time, deleted)
SELECT 88, 'API 日志', '', 2, 4, 2, 'log', 'fa:tasks', NULL, NULL,
       0, true, true, true, '', '2021-02-26 02:18:24', '1', '2026-08-14 01:49:42', 0
WHERE NOT EXISTS (SELECT 1 FROM public.system_menu WHERE id = 88);

-- 超管角色(role_id=1)菜单关联：父级 181/193/88 与子级 129/95/86/89
-- 守卫条件按 (role_id, menu_id)，避免重复执行产生重复授权
INSERT INTO public.system_role_menu
  (id, role_id, menu_id, creator, create_time, updater, update_time, deleted, tenant_id)
SELECT v.id, v.role_id, v.menu_id, 'system', now(), 'system', now(), 0, 1
FROM (VALUES
  (990002401, 1, 181),
  (990002402, 1, 193),
  (990002403, 1, 88),
  (990002404, 1, 129),
  (990002405, 1, 95),
  (990002406, 1, 86),
  (990002407, 1, 89)
) AS v(id, role_id, menu_id)
WHERE NOT EXISTS (
  SELECT 1 FROM public.system_role_menu rm
  WHERE rm.role_id = v.role_id AND rm.menu_id = v.menu_id
);

-- 兜底：历史库里这三行若为软删(deleted=1)，复活为可见基线（不动正常行）
UPDATE public.system_menu
SET deleted = 0, status = 0, visible = true, keep_alive = true, always_show = true
WHERE id IN (88, 181, 193) AND deleted = 1;

UPDATE public.system_role_menu
SET deleted = 0, updater = 'system', update_time = now()
WHERE role_id = 1 AND menu_id IN (86, 89, 95, 129, 181, 193, 88) AND deleted = 1;

-- -----------------------------------------------------------------------------
-- 2) infra_file_config：DB 存储主配置
--    本地栈未挂载宿主机文件目录，字节落 infra_file_content 最稳；
--    config 仅含对外访问域名，不含任何密钥 / 敏感配置。
-- -----------------------------------------------------------------------------
INSERT INTO public.infra_file_config
  (id, name, storage, remark, master, config, creator, create_time, updater, update_time, deleted)
SELECT 1, '默认文件存储（数据库）', 1,
       '本地演示：文件字节落 infra_file_content，不依赖容器挂载目录',
       true, '{"@class":"cn.iocoder.yudao.module.infra.framework.file.core.client.db.DBFileClientConfig","domain":"http://127.0.0.1:28081"}',
       'system', now(), 'system', now(), 0
WHERE NOT EXISTS (SELECT 1 FROM public.infra_file_config WHERE id = 1);

-- 老库若已应用过 1.0.7 早期草稿（config 缺少 @class 多态类型），补齐为 DBFileClientConfig 完整类名，
-- 否则 FileConfigDO 的 JSON 类型处理器会抛「缺少 FileClientConfig 类型」导致上传 / 合同读取 500
UPDATE public.infra_file_config
SET config = '{"@class":"cn.iocoder.yudao.module.infra.framework.file.core.client.db.DBFileClientConfig","domain":"http://127.0.0.1:28081"}',
    update_time = now()
WHERE id = 1 AND config::text NOT LIKE '%@class%';

-- 若库里已有其它主配置，避免出现两条 master=true（selectByMaster 取一条会不确定）
UPDATE public.infra_file_config SET master = false, update_time = now()
WHERE master = true AND id <> 1
  AND EXISTS (SELECT 1 FROM public.infra_file_config WHERE id = 1);

-- -----------------------------------------------------------------------------
-- 2.5) infra_file / infra_file_content：内置演示合同模板 PDF 与演示印章 PNG
--      文件字节以 bytea 十六进制直接落库（DB 存储 config_id=1），无需额外上传；
--      解锁合同「新建 → 生成 PDF → 预览 → 盖章签署」全链路，无外部依赖。
--      url 规则与 DBFileClient.formatFileUrl 一致：
--      {domain}/admin-api/infra/file/{configId}/get/{path}
-- -----------------------------------------------------------------------------
INSERT INTO public.infra_file
  (id, config_id, name, path, url, type, size, creator, create_time, updater, update_time, deleted)
SELECT 107511, 1, 'contract-template-107511.pdf', 'contract/demo/contract-template-107511.pdf',
       'http://127.0.0.1:28081/admin-api/infra/file/1/get/contract/demo/contract-template-107511.pdf', 'application/pdf', 1303,
       'system', now(), 'system', now(), 0
WHERE NOT EXISTS (SELECT 1 FROM public.infra_file WHERE id = 107511);

INSERT INTO public.infra_file_content
  (id, config_id, path, content, creator, create_time, updater, update_time, deleted)
SELECT 107521, 1, 'contract/demo/contract-template-107511.pdf', decode('255044462d312e340a25e2e3cfd30a312030206f626a0a3c3c202f54797065202f436174616c6f67202f5061676573203220302052203e3e0a656e646f626a0a322030206f626a0a3c3c202f54797065202f5061676573202f4b696473205b33203020525d202f436f756e742031203e3e0a656e646f626a0a332030206f626a0a3c3c202f54797065202f50616765202f506172656e74203220302052202f4d65646961426f78205b30203020353935203834325d202f5265736f7572636573203c3c202f466f6e74203c3c202f4631203520302052203e3e203e3e202f436f6e74656e7473203420302052203e3e0a656e646f626a0a342030206f626a0a3c3c202f4c656e67746820373531203e3e0a73747265616d0a302e373520302e373520302e373520524720302e382077203430203430203531352037363220726520530a302e323020302e343520302e38352052472032207720343020373930206d2035353520373930206c20530a4254202f463120323020546620302e313220302e313620302e323420726720313530203734322054642028534d41525420484f4d4520494e5354414c4c4154494f4e20434f4e54524143542920546a2045540a4254202f463120313020546620302e343520302e343720302e35322072672032333220373232205464202854656d706c6174652044454d4f2d3130373030312920546a2045540a4254202f463120313020546620302e313220302e313620302e3234207267203732203637332054642028506172747920413a2920546a2045540a302e363520302e363820302e373220524720302e35207720373220363731206d2035323020363731206c20530a4254202f463120313020546620302e313220302e313620302e323420726720373220353839205464202850726f6a6563743a2920546a2045540a302e363520302e363820302e373220524720302e35207720373220353837206d2035323020353837206c20530a4254202f463120313020546620302e313220302e313620302e3234207267203732203530352054642028416d6f756e742028434e59293a2920546a2045540a302e363520302e363820302e373220524720302e35207720373220353033206d2035323020353033206c20530a4254202f463120313020546620302e313220302e313620302e32342072672037322034323020546420285369676e20446174653a2920546a2045540a302e363520302e363820302e373220524720302e35207720373220343138206d2035323020343138206c20530a4254202f4631203820546620302e353520302e353720302e3620726720323134203632205464202847656e657261746564206279204f70656e20536d617274205370616365202d2064656d6f2074656d706c6174652920546a2045540a656e6473747265616d0a656e646f626a0a352030206f626a0a3c3c202f54797065202f466f6e74202f53756274797065202f5479706531202f42617365466f6e74202f48656c766574696361203e3e0a656e646f626a0a787265660a3020360a303030303030303030302036353533352066200a30303030303030303135203030303030206e200a30303030303030303634203030303030206e200a30303030303030313231203030303030206e200a30303030303030323437203030303030206e200a30303030303031303439203030303030206e200a747261696c65720a3c3c202f53697a652036202f526f6f74203120302052203e3e0a7374617274787265660a313131390a2525454f460a','hex'),
       'system', now(), 'system', now(), 0
WHERE NOT EXISTS (SELECT 1 FROM public.infra_file_content WHERE id = 107521);

INSERT INTO public.infra_file
  (id, config_id, name, path, url, type, size, creator, create_time, updater, update_time, deleted)
SELECT 107512, 1, 'seal-demo-107512.png', 'contract/demo/seal-demo-107512.png',
       'http://127.0.0.1:28081/admin-api/infra/file/1/get/contract/demo/seal-demo-107512.png', 'image/png', 4372,
       'system', now(), 'system', now(), 0
WHERE NOT EXISTS (SELECT 1 FROM public.infra_file WHERE id = 107512);

INSERT INTO public.infra_file_content
  (id, config_id, path, content, creator, create_time, updater, update_time, deleted)
SELECT 107522, 1, 'contract/demo/seal-demo-107512.png', decode('89504e470d0a1a0a0000000d49484452000000c8000000c80806000000ad58ae9e000010db4944415478daed9d7bb024557dc73fd37b7715e5b1822012a52c5d0e184d90a394600c86626358df96ee0a915a448594891a440aa1284a4b48e21a4589e55b4028b15021657ca18bc9b2b1c454300d0a06f707082982019687eec2b2775fd73fe68cb733358feee9ee997e7cbf555377ee3c7abacff97dceeff73baf064992244992244992244992244992244992a466aaa322989e62e73617752c6f76a04a5480b41a02c123400483a011200242c008104121580488a0102c02446048024580080ac122402a0546918656f7f317202d06639686d4f4eb132035339c2cc632ab91f42a5cbb00690918698c629679cd2cceafc9a07404463e03c8fa3b45185391bfa9f9612d04a4884acf635455ce41ca86a56990740446ba0a1e75ec2a1bc524e72d501a064859153aecb875aefc2cd724501a00489e4accd2823631bece729d6594b300a9281c695bcb36f5f7a7bdfe22cb5c80d4c06bb41d8c4940699337e9b4d56bf41f4793f3c6977551a0d4a9ac3b4d874360541394ba947ba7ad5e4360e4ab87b678938ebc86246f525340f216b6c0980d284d82a4d31438144ed53fecaa623d458243a2a091f2bc1ebb8aab3b3b4d82436054d39bd4d99374ea0a87bc46b343aeaad4612438a42a865c5509b73a75864360343fe49a75bd4682439ab637a9932789048724482a0888e01024758024121c9220a9d940e1a842f566070a8efa42d2abbbba34765155bdc730386466cdf1269340326d2f12090e49905400903c7048b476f47dd690444d4be4a47625ee8d00242bed82439054c58b44550cad04876ed05395502b52522e2969af700e2238744bb82220a91d20558c27a5e6361465d94f54d7d8b3c946212f521d9b886645bf422ba9e850ab8c8625aa8a6b6c3b1c0a31c743328b728cea74f102a6dd65318b46349a6568a5bc432ac3568a6c5ca236b60af216cd0fb52a07c8a4de43123855bed57524ef2108e4454a06248bf7904148d36a5c8bb0b5480382f2301a402c11902c15a8d04ac63fed502b6f19475548a824a9aaf615c97b54df7bc8d3ccce8b442a7249a29ccdabc791d94f7b53bc475d5bf42679ef7e9b4a6b8b53f3209a92ad736e43a316a9429a7f7d6d80a3ac6b8c949c17b395a6ceaf99c97aa416ab99d7dbc690aa8c6b8e34e7aa7906d91638a6317d295272de2cc3d43853b1f61ba9829a73fd82a3f83288145e35c350db0a47d96156a4f0aade3d48baa150b96156a456acbe2dbbcabbfc7289145ed5131295ed74c22c4d5694a4220051fe51adc98daa8fe9945fa4cde0246d32a7c98a92f23ce5206d5b3b226fddb29b784a522d01514b25b5d5bb476524e8ca3ff28d8aabfcaa63870ab12a927ff4576655eef2da76cda908aadbfba2ae7325e99acca82e7301a2f02abfc18f024a1e4680680abcbc493501c9ba399c54fe9a0df5741537e5649cdd6ac96dc9e1d5b4d683a8812aa7bcd58b55f3b968f2e0ca4104873cb700912401224902449204882409104912209224091049122092244024498048920091240122490244920488240910b41da684b67a4d0d48da258b5a8f2051c39bea8cb35b855892244024498048920091240122494d02a4bf274b5dbd1215d82cae083b8cb4a58c84b667421bc755bbe5fb23601df02d60bd37fb95cac4bd1c7807f05ce0096f76224dba3f48ecdcd1deeca6949f5d06fc1d7018f03ce00c6ff69316d9c37381a3c3e3c2d8b9abbcd9992d67e449c06bc2f36d34e1063ab173cf4bfcfbbdd8b993bdd90f53b8ba1db173cf01fe24bc7424d026408e483c7f02b8a8c486eb32e000e036e06ee0d7c0fdc016e0f1608c3b805de1d10bc59700cb80a7004f0d8f83814343c3e681cbbcd9d70a3ad55b13cf9f123b77b037bb7fda539ce60a4e90d6008f00fb8797af889d3b19f839f0426033f05830829da1227687c7b7813f0bdf7b19f0b970dc5ee5cc017b858a3900d8e6cd6ccc397d12786b09e5b6ca9bfdb4c0e3bd20f1fcfbdeeca11261dc06bc369471d1fac898fa38385ceb16606b02c8f900e36e60b737dbe3cd1e8c9ddb168004383cd8d892f0581a1e3d9be8e9b0228199cb92d0a498d7b221766e25108797960157021f043e96c500535ce067c2719ba017250129f9b7b69678ecdf8c3323e08a148deda097af49790ecf016e29aae369ae849e817bfb2ef017c195b735d95c012c0f9ef3f1f0984f84310701cf0c1f5f006e18729cb9d0622e03f60d5e7ac19bfd3ce3293d51e2e56e4737f1ccec6d4e020e4fbcfd8fdeeca3131adb8b80eb339cc799c0ac93ddd38033527eb6036c1ad2820ed2bf036fca783ebb13cfdfeccd360e28e743809f857faff3666b47d4c9e589647ad798dffe29b03a3416bd507b5b08bfd702af00fe19f800b0c79b2dc4ce7542b94421375b0d58b083ab4208f69fe1f86b8a6e8c8b4ed2370fb89df1d60c152e95af056637eef020f0e000bbf935f0aa00c19b8175deac37e8b7002c040ffa9ae03d5700eff4660f2443326fb6a1e8847d2e876790d2e9cbc077120969ef6f2fd4b93d54fa3c7084377b6c48e3b3341162ed133a2af6d08c01bb4db173d7044ff1dd90c4f7eb64e019e1f987bdd97dd3b897ca5c0931f793bdd9f61e4c01a8557942a5a04b81ab6b58f97700770c29ab63021c003f1c064738ce4eba3d7fdb42327c6f8df2b02bfb6d6084568f48d47bba3876eee26974f5969183dc1b3b77ba37fb66e2b58712c67d5b0e63bb0568d2b4979589e7df9dc1ef5f9322fc5dd5e6a8612e67023e4c5f8c9d5b9df8ce3dc07bfa3e73601ffd6701e7857f5778b3df96dc5215a59149ec18bd3291dcae6fb09d5d025cde1766ced3edf5da45b7476f4f782cf442c744924e62c0b29318b85c0adc15de3b2624ecff56e4bcc232e762bd328402cb7bc97becdcb1e1b5c71223b63bfa7a56003a61fac952ba530ef60a71f73ec0166fb6a9e221c5d781e30724c70b89bc216271b2e81c7067cece8c49402dba176b9851fed780e33f1b7838d8c29260073b7bb61092f3dfff0da02c84329b0bb9582f745d0574bcd9ad457708953d597103f0c6a46749245aa374c788f7be009c5fc35634d95dd9761d017c6d82c1c2a18d037041ecdc4f2a9183a40cb3ee05cef666672492754b09c8288d4a64d74ed0da1f447730b3b0a9fdde6c4d8adfbd197856b81e1792f0b6e8e1128ef94819cb36caf420cff6665b06cc0302f899375b993607e973f9db1b30ba7e4c8003e0472d8383104ef57485373bbb80fdaf3e4d9556144ed8d2166108bb1b60207f9d787ec3947f7b195a1c558d1ca4979c2742b2a30b38ecae09cee3a5c01b808f4cd83b769437bbb9a032795b5f4fdbc60cdf5d4277e6eafec001fdc92fe9d7595449a7c6ce9d4a9be662a5d091637298513d3a937890f7d3ed557a4becdc3780cbbdd92f5318e4a17467211f1f3b77a137fba702aefd0ffbfeff8f097b5eee048e9de07bfba17190e9009226598f9d8bc2fcfea2a6a944195bece3125daefb00c7d11d94fb658aafbf2ff1dd0b62e7e6bdd9e7c93ff5e4b419d679d5065a33e520c98d1962e74e013e51e69e0ad3f0200f0ca8943c497a94a1309701c999c38fd2edfb4f3b8fe71cba2be68e0bff5f183bf79037bb3647a3f2dfb1736b817be82e20dbeacde64784541701ef64712ce5ebc0b5a458f3c0f0f5123d3d7fd0e2aca2c74118dce5dd8ee9ee193dc34d210f39724a1ee47d74d7b8ffdee0b34c72f3663b63e74e037e10669076804f054836e628b3eb52c0bd37dd71a39589e93a6bd3aef31f72cc2705e0011e2d79e562da3c68a21c24adcde5edb68fa6bc25fdb20226962d49f99b1e786fe2a5aff4cd0f4b6bcc5b8053809e475b0a5c1a3b77588ef2382b76ee8f47bcffac1006f6e0f81570621e38122bfaa21483b165eba0562d984a998b6c0e89659a56605492fee41406f8f430f76759624af97939aeefaed8b9d3e94eb88c42a2fbd5d8b9bff0668f6484636d3897f362e76ea4bb74787d624ac551c05712467413704ad6df19a23f4d86b929eda28c30fc16e0cfe94e3bdacae20acbdd2c4ec5796b22bf783b7059787e706824ef9bc67e6ed3eec5dabf8063ec9d22efb8143884c535d86ff766db7336021b62e72e09615b2f96ff5cecdc49de6c4f4a380e003e9478e965e17167ecdc67e98eaa5f926804be03bc2befb927f4bac4f3eba7054858cb726ca88bc7e80ef6ded7b759c39eb0847861c05493cb120d7134cd753073252db31d0ac8806d214f4cf6e787496911ddfefed34352ba3d18cd7e8cd82329ac3afb3c8b3b762c00eff66677167499ebe8ce1aed75af1e0f9cddd71130aa8c1e8e9d3b21846c2725bcc40ae0e37d1fff12707e5af85218e98b595cfabc0df831e906139716f0f3fb848e0526dcb06192b0fc99d475f3ead8b9bd804f857fbf1f3bb72a61440ba140af06cea53b7df98dc0ff79b3dbc6ec3af8e9be1e958bbdd9f70a6c047603efeadb19e4d0be29d9e38e71b737bb307454ac056e64f0b2d8fdf8ffdb01e555321f5befcd768cf8ecbe439e0fd221a07190b41b2aa44dd8ef0fb1644f57c6cefda537bb3eb14f54effde574775d3c3576ee5c6ff6a31187ff9bd052ad0b71eeba14a7b4222324f7c5ce9d1fcee91c6f76cd84b0eda23b0bf5bad8b997d05d2fb32a31eb7735b03a766e03f0893c3b4d866d3c5f9578e972d20f262eef3bd6e1e13cf7065e1a12ff9ef68cd86a684d6299c33c8beb417abbbbec0c0dc3eef0f76d7d9ef9a0502e0fa4b8e435454d49ea1408c817faa6b6a7d166c218497f4215ba24df1d62fe64b7e0b5c005bd45fd43cee569c0bc37db36e0bd730314bf0d39d1ca44ccbfc39bfd41caeb7d466fd38002cbf0b0e0355f3ba06e3602ff90757a49ecdc72e05f13ddbb9bbcd9cbc75d5ba22b7e8737bba1af03e4d6218deb0bc2c60c4594c55fb1b8c3e499deecaa6975ed961562dd93710fd58b81a3876d55efcde6bdd9c743cf4bd26bbc09b8316c5037ac801e1d0447d0d5c100d786702cd92b7657060f50281cbdf5ebdeec1dc009c1a8937a4508478f9aa053e3c78916f56369aecd9bad0f8f1bfade7b6848fef283a2e008ba286dc74c997722880aacdcbf075e0c7c13f86c8aaf9ce5cd1e1f773f076f767780e29c04808fd3ddce7492f3bc87ee7e52fdda04fc2dd598797aab373b89ee04cbdb93bd3959274d7ab3fff566ef055e4d776ce55f0a38c58dc0ff845d203f0abcda9b9d52e2ad9cf74be33dcab84d47a7a4247cdfb4adf12038865d68d8a5f093c007bcd92f729cdf7be8f6b3df0edc1c3cd42dbd2e46aab576644988c75f0fac1e362d8506dee73ceb8d706a0348966eb9e445e99eebd2201b9895f7a8c43d0af3b41892e0a0ce37f14c4bb52091f2c05166c4115565a9e3a0c21024ed826316b3752b116265bd882ab95869fa21f6acba742b7f9ff461852548da054795ea3baadaae12795a1489daef385295d06a261e4449bb54f5a47ce621962091ea020755df2776182402a5be605471aca3728064690594b82b219f654e1ad5612b4841223866d56113d565bf544122385a078820111c5586032ab4c35d9e42d3d8497d46c7eb0447a57ab126f524f22682a3151e6452031f06873c497da78e54a9ee3a7599dda990abf95ea38af51535e16e400ab90447ab3c481ee31e0587bc49797593b751aa6add74eab898264fc82550ca03a36970d4e64626938649ca4daa1b4ed5a51e3a755f9a296f22af21404af62602657a60d4adac3b4d59e45f14286d87254d791459fe02a406de44a0a4bffe36788dc60052566bd61658b25c679bbc46a300296a30304b6b59e70acf724d6595ab00691828e38e5d652398e4bc054643019956058f3bfe2c8d23cfb9098c960052f41cac228daa08032af237a7554e02a405a0a43582594e909cc5f935b9b7aff180946db479167ad5f177dbd60dde1a40a6d9ba573907111802a4328654a661d5fdfc058840a1899b4b0b10c12269f2a60011280243800816412140048ba0102002464008104123180488e0110492244992244992244992244992244992341dfd0ec9306ab5c4f2f9810000000049454e44ae426082','hex'),
       'system', now(), 'system', now(), 0
WHERE NOT EXISTS (SELECT 1 FROM public.infra_file_content WHERE id = 107522);

-- -----------------------------------------------------------------------------
-- 3) ele_contract_template：标准《智能家居系统安装服务合同》模板（启用）
--    PDF 底稿即 2.5 内置的 infra_file 107511（1 页 A4），pdf_url 指向其 DB 存储 URL；
--    fields 为 4 个可替换占位字段（甲方客户名 / 项目名 / 金额 / 签署日期），坐标为 percent。
-- -----------------------------------------------------------------------------
INSERT INTO public.ele_contract_template
  (id, tenant_id, name, template_no, pdf_url, page_count, fields, base_images, description,
   enabled, creator, updater, create_time, update_time, deleted)
SELECT 107001, 1, '智能家居系统安装服务合同（标准模板）', 'MB-DEMO-107001', 'http://127.0.0.1:28081/admin-api/infra/file/1/get/contract/demo/contract-template-107511.pdf', 1,
'[
  {"key":"partyA","label":"甲方客户名","type":"text","page":1,"coordMode":"percent","x":40,"y":18,"width":50,"height":4,"fontSize":10},
  {"key":"projectName","label":"项目名称","type":"text","page":1,"coordMode":"percent","x":40,"y":28,"width":50,"height":4,"fontSize":10},
  {"key":"contractAmount","label":"合同金额（元）","type":"amount","page":1,"coordMode":"percent","x":40,"y":38,"width":50,"height":4,"fontSize":10},
  {"key":"signDate","label":"签署日期","type":"date","page":1,"coordMode":"percent","x":40,"y":48,"width":50,"height":4,"fontSize":10}
]'::jsonb,
'{}'::jsonb,
'标准《智能家居系统安装服务合同》模板：甲方（客户）与乙方就智能家居系统安装服务达成约定。'
||'内置 1 页 PDF 底稿（infra_file 107511）；占位字段：partyA 甲方客户名、projectName 项目名称、contractAmount 合同金额、signDate 签署日期。',
1, 'system', 'system', now(), now(), 0
WHERE NOT EXISTS (SELECT 1 FROM public.ele_contract_template WHERE id = 107001);

-- 老库若已应用过早期 1.0.7 草稿（pdf_url 为空），补齐 PDF 底稿与字段坐标
UPDATE public.ele_contract_template
SET pdf_url = 'http://127.0.0.1:28081/admin-api/infra/file/1/get/contract/demo/contract-template-107511.pdf',
    page_count = 1,
    fields = '[
  {"key":"partyA","label":"甲方客户名","type":"text","page":1,"coordMode":"percent","x":40,"y":18,"width":50,"height":4,"fontSize":10},
  {"key":"projectName","label":"项目名称","type":"text","page":1,"coordMode":"percent","x":40,"y":28,"width":50,"height":4,"fontSize":10},
  {"key":"contractAmount","label":"合同金额（元）","type":"amount","page":1,"coordMode":"percent","x":40,"y":38,"width":50,"height":4,"fontSize":10},
  {"key":"signDate","label":"签署日期","type":"date","page":1,"coordMode":"percent","x":40,"y":48,"width":50,"height":4,"fontSize":10}
]'::jsonb,
    description = '标准《智能家居系统安装服务合同》模板：甲方（客户）与乙方就智能家居系统安装服务达成约定。'
      ||'内置 1 页 PDF 底稿（infra_file 107511）；占位字段：partyA 甲方客户名、projectName 项目名称、contractAmount 合同金额、signDate 签署日期。',
    update_time = now()
WHERE id = 107001 AND (pdf_url IS NULL OR pdf_url = '');

-- 3.1) ele_seal：内置 1 枚启用的演示合同章（默认章），image_url 指向 2.5 的 PNG
--      仅当租户内尚无默认启用章时插入，避免触发 uk_ele_seal_default 唯一约束
INSERT INTO public.ele_seal
  (id, tenant_id, name, seal_type, image_url, image_width, image_height, opacity,
   default_flag, enabled, creator, updater, create_time, update_time, deleted)
SELECT 107201, 1, '演示·合同专用章', 2, 'http://127.0.0.1:28081/admin-api/infra/file/1/get/contract/demo/seal-demo-107512.png', 200, 200, 100,
       1, 1, 'system', 'system', now(), now(), 0
WHERE NOT EXISTS (SELECT 1 FROM public.ele_seal WHERE id = 107201)
  AND NOT EXISTS (SELECT 1 FROM public.ele_seal WHERE tenant_id = 1 AND deleted = 0 AND default_flag = 1 AND enabled = 1);

-- -----------------------------------------------------------------------------
-- 4) crm_aftersale_solution：售后解决方式（status=0 启用）
-- -----------------------------------------------------------------------------
INSERT INTO public.crm_aftersale_solution
  (id, tenant_id, name, sort, status, creator, create_time, updater, update_time, deleted)
SELECT v.id, 1, v.name, v.sort, 0, 'system', now(), 'system', now(), 0
FROM (VALUES
  (107101, '现场调试完成', 1),
  (107102, '更换配件', 2),
  (107103, '远程指导解决', 3)
) AS v(id, name, sort)
WHERE NOT EXISTS (
  SELECT 1 FROM public.crm_aftersale_solution s WHERE s.id = v.id
);

-- 4.5) FMS 主键序列（DO 使用 @KeySequence；PostgreSQL 下 id-type=NONE 会自动适配为 INPUT 走序列）
--      起始值避开 1.0.7 种子内置的小号 id（107xxx），后续新建账套/科目/凭证不会撞主键
CREATE SEQUENCE IF NOT EXISTS public.fms_account_set_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_account_user_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_assist_combination_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_auxiliary_item_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_auxiliary_type_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_balance_sheet_config_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_balance_sheet_report_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_cash_flow_extend_config_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_cash_flow_extend_data_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_cash_flow_statement_config_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_cash_flow_statement_report_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_closing_period_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_closing_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_closing_template_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_closing_voucher_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_currency_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_digest_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_finance_indicator_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_finance_parameter_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_income_statement_config_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_income_statement_report_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_initial_balance_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_report_template_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_subject_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_subject_template_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_voucher_entry_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_voucher_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_voucher_template_category_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_voucher_template_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_voucher_word_seq START WITH 10000001;

-- -----------------------------------------------------------------------------
-- 5) FMS：账套 / 币种 / 财务参数 / 账套成员 / 凭证字 / 标准科目
--    会计标准：1 小企业会计准则；科目编码规则 4-2-2-2；方向 1 借 2 贷；状态 0 启用。
-- -----------------------------------------------------------------------------

-- 5.1 默认账套
INSERT INTO public.fms_account_set
  (tenant_id, id, company_code, company_name, company_profile, industry, location,
   legal_representative, legal_representative_id_number, business_license_number,
   organization_code, remark, contact_name, office_telephone, mobile, fax_number,
   qq_number, email, other_contact, address, currency_id, start_time, standard, initialized,
   creator, create_time, updater, update_time, deleted)
SELECT 1, 107001, 'DEMO-107001', '演示·智能空间服务账套', '', '智能家居', '本地演示',
       '', '', '', '', '演示账套（小企业会计准则），标准科目已内置',
       '', '', '138****0000', '', '', '', '', '',
       107001, '2026-01-01 00:00:00', 1, true,
       'system', now(), 'system', now(), 0
WHERE NOT EXISTS (SELECT 1 FROM public.fms_account_set WHERE id = 107001);

-- 5.2 本位币（人民币）
INSERT INTO public.fms_currency
  (tenant_id, id, code, name, exchange_rate, standard, account_set_id,
   creator, create_time, updater, update_time, deleted)
SELECT 1, 107001, 'RMB', '人民币', 1, true, 107001,
       'system', now(), 'system', now(), 0
WHERE NOT EXISTS (SELECT 1 FROM public.fms_currency WHERE id = 107001);

-- 5.3 财务参数
INSERT INTO public.fms_finance_parameter
  (tenant_id, id, account_set_id, level, subject_code_rule, ledger_balance_mode,
   deficit_check, voucher_review_required, asset_period_locked,
   taxpayer_name, taxpayer_number, creator, create_time, updater, update_time, deleted)
SELECT 1, 107001, 107001, 4, '4-2-2-2', 1, false, false, false,
       '演示·智能空间服务账套', '', 'system', now(), 'system', now(), 0
WHERE NOT EXISTS (SELECT 1 FROM public.fms_finance_parameter WHERE id = 107001);

-- 5.4 账套成员：admin(user_id=1) 为账套 OWNER，否则录凭证过不了写权限校验
INSERT INTO public.fms_account_user
  (tenant_id, id, account_set_id, user_id, default_status, founder, level,
   creator, create_time, updater, update_time, deleted)
SELECT 1, 107001, 107001, 1, true, true, 1,
       'system', now(), 'system', now(), 0
WHERE NOT EXISTS (SELECT 1 FROM public.fms_account_user WHERE id = 107001);

-- 5.5 凭证字
INSERT INTO public.fms_voucher_word
  (tenant_id, id, name, print_title, default_status, sort, account_set_id,
   creator, create_time, updater, update_time, deleted)
SELECT 1, v.id, v.name, v.print_title, v.default_status, v.sort, 107001,
       'system', now(), 'system', now(), 0
FROM (VALUES
  (107001, '记', '记账凭证', true, 1),
  (107002, '收', '收款凭证', false, 2),
  (107003, '付', '付款凭证', false, 3),
  (107004, '转', '转账凭证', false, 4)
) AS v(id, name, print_title, default_status, sort)
WHERE NOT EXISTS (SELECT 1 FROM public.fms_voucher_word w WHERE w.id = v.id);

-- 5.6 科目模板（fms_subject_template）：供后续「初始化科目」复用
INSERT INTO public.fms_subject_template
  (id, code, name, parent_id, type, category, balance_direction, quantity_unit,
   cash, status, level, quantity_accounting, creator, create_time, updater, update_time, deleted)
SELECT v.id, v.code, v.name, 0, v.type, v.category, v.direction, NULL,
       v.cash, 0, 1, false, 'system', now(), 'system', now(), 0
FROM (VALUES
  (107201, '1001', '库存现金',       1, 1, 1, true),
  (107202, '1002', '银行存款',       1, 1, 1, true),
  (107203, '1122', '应收账款',       1, 1, 1, false),
  (107204, '1221', '其他应收款',     1, 1, 1, false),
  (107205, '2202', '应付账款',       2, 1, 2, false),
  (107206, '2241', '其他应付款',     2, 1, 2, false),
  (107207, '4001', '实收资本',       3, 1, 2, false),
  (107208, '4002', '资本公积',       3, 1, 2, false),
  (107209, '5001', '生产成本',       4, 1, 1, false),
  (107210, '5051', '主营业务收入',   5, 1, 2, false),
  (107211, '5401', '主营业务成本',   5, 5, 1, false),
  (107212, '6602', '管理费用',       5, 3, 1, false)
) AS v(id, code, name, type, category, direction, cash)
WHERE NOT EXISTS (SELECT 1 FROM public.fms_subject_template t WHERE t.id = v.id);

-- 5.7 账套内标准科目（fms_subject，挂在账套 107001 下；守卫按账套+编码）
INSERT INTO public.fms_subject
  (tenant_id, id, account_set_id, code, name, parent_id, type, category, balance_direction,
   quantity_unit, cash, status, level, quantity_accounting, auxiliary_type_ids, currency_ids,
   creator, create_time, updater, update_time, deleted)
SELECT 1, v.id, 107001, v.code, v.name, 0, v.type, v.category, v.direction,
       NULL, v.cash, 0, 1, false, '[]', '[]',
       'system', now(), 'system', now(), 0
FROM (VALUES
  (107301, '1001', '库存现金',       1, 1, 1, true),
  (107302, '1002', '银行存款',       1, 1, 1, true),
  (107303, '1122', '应收账款',       1, 1, 1, false),
  (107304, '1221', '其他应收款',     1, 1, 1, false),
  (107305, '2202', '应付账款',       2, 1, 2, false),
  (107306, '2241', '其他应付款',     2, 1, 2, false),
  (107307, '4001', '实收资本',       3, 1, 2, false),
  (107308, '4002', '资本公积',       3, 1, 2, false),
  (107309, '5001', '生产成本',       4, 1, 1, false),
  (107310, '5051', '主营业务收入',   5, 1, 2, false),
  (107311, '5401', '主营业务成本',   5, 5, 1, false),
  (107312, '6602', '管理费用',       5, 3, 1, false)
) AS v(id, code, name, type, category, direction, cash)
WHERE NOT EXISTS (
  SELECT 1 FROM public.fms_subject s WHERE s.account_set_id = 107001 AND s.code = v.code
);

-- -----------------------------------------------------------------------------
-- 6) IoT 中性演示数据：客户 / 项目 / 空间 / 虚拟网关 / 设备 / 告警规则
-- -----------------------------------------------------------------------------

-- 6.1 演示客户
INSERT INTO public.crm_customer
  (id, tenant_id, dept_id, owner_id, customer_no, name, company_name, project_name, phone,
   region_code, address, status, level, area_size, house_type, channel_id, source_id,
   price_level_id, stage, demand, remark, next_follow_time,
   creator, create_time, updater, update_time, deleted,
   pool_status, assign_time, last_follow_time, reclaim_count, release_time)
SELECT 107001, 1, 100, 1, 'DEMO-C-107001', '演示·大锅样板间', '', '演示·大锅样板间智能化项目',
       '138****0001', '', '', 1, NULL, NULL, '', NULL, NULL, NULL, '', '',
       '中性演示客户', NULL,
       'system', now(), 'system', now(), 0,
       1, NULL, NULL, 0, NULL
WHERE NOT EXISTS (SELECT 1 FROM public.crm_customer WHERE id = 107001);

-- 6.2 演示项目（挂到演示客户下）
INSERT INTO public.prj_project
  (id, tenant_id, dept_id, project_no, name, customer_id, plan_id, contract_id, template_id,
   manager_id, status, start_date, plan_end_date, address,
   creator, create_time, updater, update_time, deleted,
   contract_no, sign_time, sign_status)
SELECT 107001, 1, 100, 'DEMO-P-107001', '演示·大锅样板间智能化项目', 107001, NULL, NULL, NULL,
       1, 1, '2026-01-01', NULL, '',
       'system', now(), 'system', now(), 0,
       '', NULL, 1
WHERE NOT EXISTS (SELECT 1 FROM public.prj_project WHERE id = 107001);

-- 6.3 演示空间（项目下的房间）
INSERT INTO public.iot_space
  (id, tenant_id, project_id, parent_id, name, space_type, path, level, sort, remark,
   creator, create_time, updater, update_time, deleted)
SELECT 107001, 1, 107001, 0, '客厅', 4, '/107001/', 1, 1, '演示空间',
       'system', now(), 'system', now(), 0
WHERE NOT EXISTS (SELECT 1 FROM public.iot_space WHERE id = 107001);

-- 6.4 虚拟 HA 网关（virtual:// 通道，免 access_token）
INSERT INTO public.iot_ha_instance
  (id, tenant_id, name, base_url, access_token, location, version, status, last_heartbeat,
   last_error, frp_config, remark, project_id, space_id, local_url, access_url,
   frp_enabled, frp_server_id, frp_remote_port, frp_status, frp_last_seen,
   creator, create_time, updater, update_time, deleted)
SELECT 107001, 1, '演示·虚拟网关', 'virtual://ha-demo', '', '', '', 1, NULL,
       '', NULL, '虚拟演示实例（virtual:// 通道）', 107001, 107001, '', '',
       false, NULL, NULL, 0, NULL,
       'system', now(), 'system', now(), 0
WHERE NOT EXISTS (SELECT 1 FROM public.iot_ha_instance WHERE id = 107001);

-- 6.5 演示设备：温度传感器（state=35，配合 >30 阈值规则可命中严重告警）
INSERT INTO public.iot_device
  (id, tenant_id, instance_id, entity_id, friendly_name, domain, device_class, area_name,
   manufacturer, model, product_id, project_id, room_name, state, attributes, available,
   last_changed, last_synced, remark, is_virtual,
   creator, create_time, updater, update_time, deleted)
SELECT 107401, 1, 107001, 'sensor.demo_temp', '演示·客厅温度传感器', 'sensor', 'temperature', '客厅',
       '', '', NULL, 107001, '客厅', '35',
       '{"friendly_name":"演示·客厅温度传感器","device_class":"temperature","unit_of_measurement":"°C","current_temperature":35}',
       true, NULL, NULL, '演示设备', true,
       'system', now(), 'system', now(), 0
WHERE NOT EXISTS (
  SELECT 1 FROM public.iot_device d
  WHERE d.instance_id = 107001 AND d.entity_id = 'sensor.demo_temp'
);

-- 6.6 演示设备：客厅主灯
INSERT INTO public.iot_device
  (id, tenant_id, instance_id, entity_id, friendly_name, domain, device_class, area_name,
   manufacturer, model, product_id, project_id, room_name, state, attributes, available,
   last_changed, last_synced, remark, is_virtual,
   creator, create_time, updater, update_time, deleted)
SELECT 107402, 1, 107001, 'light.demo_1', '演示·客厅主灯', 'light', 'light', '客厅',
       '', '', NULL, 107001, '客厅', 'on',
       '{"friendly_name":"演示·客厅主灯","brightness":255,"brightness_pct":100}',
       true, NULL, NULL, '演示设备', true,
       'system', now(), 'system', now(), 0
WHERE NOT EXISTS (
  SELECT 1 FROM public.iot_device d
  WHERE d.instance_id = 107001 AND d.entity_id = 'light.demo_1'
);

-- 6.7 阈值告警规则：温度 > 30°C → 严重(level=3)
INSERT INTO public.iot_alert_rule
  (id, tenant_id, name, type, target_id, "operator", threshold, level, enabled, notify_channel,
   remark, creator, create_time, updater, update_time, deleted)
SELECT 107001, 1, '演示·温度超阈值严重告警', 3, 107401, 'gt', 30, 3, true, 1,
       '演示规则：温度 > 30°C 触发严重告警',
       'system', now(), 'system', now(), 0
WHERE NOT EXISTS (SELECT 1 FROM public.iot_alert_rule WHERE id = 107001);
