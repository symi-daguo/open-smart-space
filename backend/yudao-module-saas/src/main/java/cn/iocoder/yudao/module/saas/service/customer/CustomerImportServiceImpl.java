/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.customer;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.http.HttpUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerImportExecuteRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerImportPrecheckRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerDO;
import cn.iocoder.yudao.module.saas.dal.mysql.customer.CustomerMapper;
import cn.iocoder.yudao.module.saas.enums.CustomerImportErrorCode;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 客户批量导入实现
 *
 * 客户需求纪要 R6b：客户信息必须能外部批量导入，不能只做表单提交。
 *
 * 三个设计决定（都是为了「导 800 条时不要一条错就全废」）：
 *   1. 预检与执行走同一个 prepare()：预检看到的数字就是执行时会发生的数字，
 *      两处各写一套校验必然有一天对不上；
 *   2. 每 500 行一个独立事务：第 2 批挂了，第 1 批已经落库的 500 条不受影响；
 *   3. 整批写失败时降级成「逐行各自事务」重试，把坏行单独摘出来 ——
 *      一条手机号重复不该让同批另外 499 条白导。
 */
@Service
@Slf4j
public class CustomerImportServiceImpl implements CustomerImportService {

    /** 每批行数：500 行一次 insert batch，事务持锁时间短，失败只回滚 500 行 */
    private static final int BATCH_SIZE = 500;
    /**
     * 单次导入行数上限
     *
     * 客户是「一个人一条」，量级远小于 SKU；8000 行同步导已经要几秒，
     * 再多应该分批导（本接口按手机号判重，分批导和一次导结果一样）。
     */
    private static final int MAX_ROWS_PER_IMPORT = 8000;
    /** 手机号查库时每批 IN 的数量，别把 8000 个占位符塞进一条 SQL */
    private static final int PHONE_QUERY_CHUNK = 500;

    private static final String CUSTOMER_NO_PREFIX = "KH";
    private static final int CUSTOMER_NO_MAX_SEQ = 9999;
    private static final DateTimeFormatter NO_DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");

    private static final int POOL_STATUS_PRIVATE = 1;
    private static final int POOL_STATUS_PUBLIC = 2;
    private static final int DEFAULT_STATUS = 1;

    @Resource
    private CustomerMapper customerMapper;
    @Resource
    private PlatformTransactionManager transactionManager;

    private final CustomerImportFileReader fileReader = new CustomerImportFileReader();
    private final CustomerImportRowParser rowParser = new CustomerImportRowParser();

    // ==================== 模板 ====================

    /**
     * 模板列与 CustomerImportFileReader 的别名表一一对应，改列名要同时改那边
     *
     * 「所属门店」填部门名称而不是 id：客户拿到的是从原系统导出的表，
     * 他不可能知道我们 system_dept 的雪花 id 是多少。
     */
    private static final String TEMPLATE_HEADER = "客户姓名,联系电话,客户名称,项目名称,所属门店,"
            + "客户状态,客户级别,房屋面积,房屋户型,省市区编码,详细地址,施工阶段,客户需求,备注,下次跟进时间";

    @Override
    public void writeTemplate(HttpServletResponse response) throws IOException {
        StringBuilder sb = new StringBuilder(1024);
        // BOM 必须自己写：setCharacterEncoding 只影响字节编码，不会加 BOM，
        // 少了它 Excel 双击打开中文全是乱码，这是常见被投诉的一条
        sb.append('\uFEFF');
        sb.append("# 客户导入模板：前 3 行为说明，第 4 行为表头（请勿改动列名），第 5 行为示例（导入前请删除）。\n");
        sb.append("# 「所属门店」填门店/部门名称（必须已存在）；「客户状态」填 1资源 2意向 3签约 4流失，留空按资源客户。\n");
        sb.append("# 支持 .xlsx / .xls / .csv；CSV 必须存成 UTF-8（Excel「另存为 CSV UTF-8」）。手机号留空不算重复，填写则全租户内不能重复。\n");
        sb.append(TEMPLATE_HEADER).append('\n');
        sb.append("示例客户（导入前请删除）,13800138000,示例装饰公司,大锅小区3-1801,总公司,2,1,128.50,三室两厅,"
                + "310000,示例市示例区示例路1号,待量房,全屋智能含灯光窗帘,由原系统迁移,yyyy-MM-dd HH:mm\n");
        response.setCharacterEncoding("UTF-8");
        response.setContentType("text/csv;charset=UTF-8");
        response.addHeader("Content-Disposition",
                "attachment;filename=" + HttpUtils.encodeUtf8("客户导入模板.csv"));
        response.getOutputStream().write(sb.toString().getBytes(StandardCharsets.UTF_8));
        response.flushBuffer();
    }

    // ==================== 预检 ====================

    @Override
    public CustomerImportPrecheckRespVO precheck(MultipartFile file) {
        Prepared prepared = prepare(file);
        CustomerImportPrecheckRespVO resp = new CustomerImportPrecheckRespVO();
        resp.setTotalRows(prepared.rows.size());
        resp.setValidRows(prepared.valid.size());
        resp.setInvalidRows(prepared.invalidRows);
        resp.setDuplicateRows(prepared.duplicateRows);
        resp.setErrorCount(prepared.errorCount);
        resp.setRecognizedColumns(prepared.recognized);
        resp.setUnrecognizedColumns(prepared.unrecognized);
        resp.getTips().addAll(prepared.tips);

        for (CustomerImportRow row : prepared.rows) {
            if (!row.hasError()) {
                if (resp.canSample()) {
                    resp.getSampleRows().add(sampleOf(row));
                }
                continue;
            }
            for (CustomerImportRow.FieldError error : row.getErrors()) {
                resp.addError(row.getRowNo(), error.getField(), error.getValue(), error.getReason());
            }
        }
        if (prepared.errorCount > resp.getErrors().size()) {
            resp.getTips().add("共 " + prepared.errorCount + " 条问题，这里只列前 " + resp.getErrors().size()
                    + " 条；修完再预检一次即可看到剩下的");
        }
        log.info("[precheck][共 {} 行，可导入 {} 行，重复 {} 行，错误 {} 条]",
                resp.getTotalRows(), resp.getValidRows(), resp.getDuplicateRows(), prepared.errorCount);
        return resp;
    }

    // ==================== 执行 ====================

    @Override
    public CustomerImportExecuteRespVO execute(MultipartFile file) {
        long start = System.currentTimeMillis();
        CustomerImportExecuteRespVO resp = new CustomerImportExecuteRespVO();
        Prepared prepared = prepare(file);
        resp.getTips().addAll(prepared.tips);

        // 1. 解析就有问题的行不参与落库，但必须如实计入失败（静默跳过会让用户以为全导进去了）
        for (CustomerImportRow row : prepared.rows) {
            if (row.hasError()) {
                resp.addFailure(row.getRowNo(), row.joinReasons());
            }
        }

        List<CustomerImportRow> valid = prepared.valid;
        if (valid.isEmpty()) {
            resp.setCostMs(System.currentTimeMillis() - start);
            resp.getTips().add("没有任何可导入的行，本次没有写库");
            return resp;
        }

        Long ownerId = SecurityFrameworkUtils.getLoginUserId();
        // 2. 一次算出今天的起始序号，整份文件顺延分配。
        //    逐行查「当天最大号」是 8000 次查询，且并发下更容易撞号；
        //    撞了也不要紧：uk_crm_customer_no 会拦下来，降级到逐行写入时再重新取号
        String prefix = CUSTOMER_NO_PREFIX + LocalDate.now().format(NO_DATE_FMT);
        int nextSeq = nextSeq(prefix);
        for (CustomerImportRow row : valid) {
            row.setCustomerNo(customerNo(prefix, nextSeq++));
        }

        // 3. 分批写，每批独立事务
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        int batchCount = (valid.size() + BATCH_SIZE - 1) / BATCH_SIZE;
        resp.setBatchCount(batchCount);
        for (int i = 0; i < batchCount; i++) {
            int from = i * BATCH_SIZE;
            int to = Math.min(from + BATCH_SIZE, valid.size());
            List<CustomerImportRow> chunk = valid.subList(from, to);
            try {
                template.executeWithoutResult(status -> customerMapper.insertBatch(toDOList(chunk, ownerId), BATCH_SIZE));
                resp.setInserted(resp.getInserted() + chunk.size());
            } catch (Exception e) {
                // 单批失败不影响已提交的批次
                resp.getFailedBatches().add(i + 1);
                log.error("[execute][第 {}/{} 批写入失败，本批 {} 行，降级为逐行写入]",
                        i + 1, batchCount, chunk.size(), e);
                insertRowByRow(template, chunk, ownerId, resp);
            }
        }

        long cost = System.currentTimeMillis() - start;
        resp.setCostMs(cost);
        if (!resp.getFailedBatches().isEmpty()) {
            resp.getTips().add("第 " + resp.getFailedBatches() + " 批整体写入失败，已改为逐行写入；"
                    + "其余批次已提交。修正失败行后重跑整份文件是安全的：手机号重复的行不会重复建客户");
        }
        log.info("[execute][新增 {} 失败 {} 批次 {}/{} 耗时 {}ms]",
                resp.getInserted(), resp.getFailed(), resp.getFailedBatches().size(), batchCount, cost);
        return resp;
    }

    /**
     * 整批失败后的降级：逐行独立事务
     *
     * 唯一索引冲突（手机号 / 客户编号）在 PG 里会让整个事务 abort，
     * 同一批后面的 insert 全部连坐 —— 所以只能一行一个事务，把坏行单独摘出来。
     * 每行重新取号，避免与「已回滚那一批用掉的号」继续撞。
     */
    private void insertRowByRow(TransactionTemplate template, List<CustomerImportRow> chunk,
                                Long ownerId, CustomerImportExecuteRespVO resp) {
        for (CustomerImportRow row : chunk) {
            try {
                template.executeWithoutResult(status -> {
                    CustomerDO customer = toDO(row, ownerId);
                    customer.setCustomerNo(nextCustomerNo());
                    customerMapper.insert(customer);
                });
                resp.setInserted(resp.getInserted() + 1);
            } catch (Exception e) {
                resp.addFailure(row.getRowNo(), reasonOf(e));
                log.warn("[insertRowByRow][第 {} 行写入失败] phone={}", row.getRowNo(), row.getPhone(), e);
            }
        }
    }

    // ==================== 预检 / 执行共用：解析 + 校验 ====================

    /**
     * 读文件 → 逐行校验 → 门店换 id → 手机号查重
     *
     * 预检和执行都走这里，保证「预检说能导 802 行」就真的是 802 行能进库。
     */
    private Prepared prepare(MultipartFile file) {
        CustomerImportFileReader.Sheet sheet = fileReader.read(file);
        Map<String, Integer> columns = fileReader.mapColumns(sheet);
        List<CustomerImportRow> rows = rowParser.parseAll(sheet, columns);
        if (rows.isEmpty()) {
            throw CustomerImportFileReader.fileError("表头下面没有任何数据行，请检查文件内容");
        }
        if (rows.size() > MAX_ROWS_PER_IMPORT) {
            throw new ServiceException(CustomerImportErrorCode.IMPORT_TOO_MANY_ROWS.getCode(), String.format(
                    CustomerImportErrorCode.IMPORT_TOO_MANY_ROWS.getMsg(), MAX_ROWS_PER_IMPORT, rows.size(),
                    (rows.size() + MAX_ROWS_PER_IMPORT - 1) / MAX_ROWS_PER_IMPORT));
        }

        Prepared prepared = new Prepared();
        prepared.rows = rows;
        prepared.recognized = fileReader.recognizedColumns(sheet, columns);
        prepared.unrecognized = fileReader.unrecognizedColumns(sheet);
        if (!prepared.unrecognized.isEmpty()) {
            prepared.tips.add("未识别的列会被忽略（不会报错）：" + String.join("、", prepared.unrecognized)
                    + "。如需导入请改列名或告诉我们加别名");
        }

        resolveDepts(rows, prepared.tips);
        checkPhones(rows);

        for (CustomerImportRow row : rows) {
            if (!row.hasError()) {
                prepared.valid.add(row);
                continue;
            }
            prepared.invalidRows++;
            prepared.errorCount += row.getErrors().size();
            if (row.isDuplicatePhone()) {
                prepared.duplicateRows++;
            }
        }
        if (!prepared.valid.isEmpty() && SecurityFrameworkUtils.getLoginUserId() == null) {
            prepared.tips.add("未获取到当前登录人，导入的客户会落到公海（未分配）");
        }
        return prepared;
    }

    /**
     * 「所属门店」名称 → deptId
     *
     * 三种失败都要说清楚：不存在、同名多个、越权（只能导入本门店）。
     * 越权这条是安全边界：列表页已经按门店收束，导入却允许写到别的门店，
     * 等于给了一个绕过门店隔离的入口。
     */
    private void resolveDepts(List<CustomerImportRow> rows, List<String> tips) {
        Map<String, Long> nameToId = new HashMap<>();
        Set<String> ambiguous = new HashSet<>();
        for (Map<String, Object> dept : customerMapper.selectDeptIdNameList()) {
            Object idValue = valueOf(dept, "id");
            Object nameValue = valueOf(dept, "name");
            if (!(idValue instanceof Number) || nameValue == null) {
                continue;
            }
            String name = String.valueOf(nameValue).trim();
            Long id = ((Number) idValue).longValue();
            if (nameToId.putIfAbsent(name, id) != null) {
                ambiguous.add(name);
            }
        }
        if (nameToId.isEmpty()) {
            tips.add("系统里还没有任何部门/门店，请先在「部门管理」里建门店，否则每一行都会因为门店不存在而失败");
        }
        boolean superAdmin = DeptScopeUtils.isSuperAdmin();
        Long ownDeptId = SecurityFrameworkUtils.getLoginUserDeptId();
        for (CustomerImportRow row : rows) {
            if (!CustomerImportFileReader.notBlank(row.getDeptName())) {
                continue;
            }
            String name = row.getDeptName().trim();
            Long deptId = nameToId.get(name);
            if (deptId == null) {
                row.addError("deptName", row.getDeptName(), ambiguous.contains(name)
                        ? "门店「" + name + "」在同租户内有多个同名部门，请先在部门管理里改成唯一名称"
                        : "门店「" + name + "」不存在，请核对门店名称（可参考客户列表的门店筛选）");
                continue;
            }
            if (!superAdmin && ownDeptId != null && !ownDeptId.equals(deptId)) {
                row.addError("deptName", row.getDeptName(),
                        "无权把客户导入到其他门店（你只能导入本门店的客户）");
                continue;
            }
            row.setDeptId(deptId);
        }
    }

    /**
     * 手机号重复：文件内 + 库里已存在
     *
     * 两种都记失败，不静默跳过 —— 客户导入最常见的场景就是「这份表里有一半人之前录过了」，
     * 悄悄跳过会让用户以为 800 条都进去了，实际只进了 400 条。
     */
    private void checkPhones(List<CustomerImportRow> rows) {
        Map<String, Integer> firstRowByPhone = new HashMap<>();
        for (CustomerImportRow row : rows) {
            if (row.hasError() || row.getPhone() == null) {
                continue;
            }
            Integer firstRow = firstRowByPhone.putIfAbsent(row.getPhone(), row.getRowNo());
            if (firstRow != null) {
                row.addError("phone", row.getPhone(), "与第 " + firstRow + " 行的联系电话重复");
                row.setDuplicatePhone(true);
            }
        }

        Set<String> phones = new LinkedHashSet<>();
        for (CustomerImportRow row : rows) {
            if (!row.hasError() && row.getPhone() != null) {
                phones.add(row.getPhone());
            }
        }
        if (phones.isEmpty()) {
            return;
        }
        Set<String> existing = new HashSet<>();
        List<String> buffer = new ArrayList<>(PHONE_QUERY_CHUNK);
        for (String phone : phones) {
            buffer.add(phone);
            if (buffer.size() >= PHONE_QUERY_CHUNK) {
                existing.addAll(customerMapper.selectExistingPhones(buffer));
                buffer.clear();
            }
        }
        if (!buffer.isEmpty()) {
            existing.addAll(customerMapper.selectExistingPhones(buffer));
        }
        if (existing.isEmpty()) {
            return;
        }
        for (CustomerImportRow row : rows) {
            if (!row.hasError() && row.getPhone() != null && existing.contains(row.getPhone())) {
                row.addError("phone", row.getPhone(), "手机号已在客户库里存在，不能重复建客户");
                row.setDuplicatePhone(true);
            }
        }
    }

    // ==================== 行 → DO ====================

    private List<CustomerDO> toDOList(List<CustomerImportRow> chunk, Long ownerId) {
        List<CustomerDO> list = new ArrayList<>(chunk.size());
        for (CustomerImportRow row : chunk) {
            list.add(toDO(row, ownerId));
        }
        return list;
    }

    /**
     * 行 → DO
     *
     * 归属口径与表单新增一致（CustomerServiceImpl.createCustomer）：
     * 有登录人 → 归他 + 进私海(1)；完全没有登录人 → 落公海(2)。
     * 不一致的话会出现「owner_id 有值但 pool_status 还是 2」的矛盾数据。
     */
    private CustomerDO toDO(CustomerImportRow row, Long ownerId) {
        CustomerDO customer = new CustomerDO();
        customer.setDeptId(row.getDeptId());
        customer.setOwnerId(ownerId);
        customer.setCustomerNo(row.getCustomerNo());
        customer.setName(row.getName());
        customer.setCompanyName(row.getCompanyName());
        customer.setProjectName(row.getProjectName());
        customer.setPhone(row.getPhone());
        customer.setRegionCode(row.getRegionCode());
        customer.setAddress(row.getAddress());
        customer.setStatus(row.getStatus() == null ? DEFAULT_STATUS : row.getStatus());
        customer.setLevel(row.getLevel());
        customer.setAreaSize(row.getAreaSize());
        customer.setHouseType(row.getHouseType());
        customer.setStage(row.getStage());
        customer.setDemand(row.getDemand());
        customer.setRemark(row.getRemark());
        customer.setNextFollowTime(row.getNextFollowTime());
        customer.setPoolStatus(ownerId == null ? POOL_STATUS_PUBLIC : POOL_STATUS_PRIVATE);
        return customer;
    }

    // ==================== 客户编号 ====================

    /** 当天最大序号 + 1；格式 KH + yyyyMMdd + 4 位定长，同前缀内字符串倒序即数值倒序 */
    private int nextSeq(String prefix) {
        List<CustomerDO> lasts = customerMapper.selectList(new LambdaQueryWrapperX<CustomerDO>()
                .likeRight(CustomerDO::getCustomerNo, prefix)
                .orderByDesc(CustomerDO::getCustomerNo)
                .last("LIMIT 1"));
        if (lasts.isEmpty()) {
            return 1;
        }
        String lastNo = lasts.get(0).getCustomerNo();
        if (lastNo == null || lastNo.length() <= prefix.length()) {
            return 1;
        }
        try {
            return Integer.parseInt(lastNo.substring(prefix.length())) + 1;
        } catch (NumberFormatException e) {
            // 只有人工塞过非法编号才会走到这里；从 0001 重来，撞号由唯一索引兜底
            log.warn("[nextSeq][编号后缀非数字，序号从 1 重新开始] customerNo={}", lastNo);
            return 1;
        }
    }

    /** 逐行降级写入时用：每次都重新查当天最大号，保证不回退到已用过的号 */
    private String nextCustomerNo() {
        String prefix = CUSTOMER_NO_PREFIX + LocalDate.now().format(NO_DATE_FMT);
        return customerNo(prefix, nextSeq(prefix));
    }

    private String customerNo(String prefix, int seq) {
        if (seq > CUSTOMER_NO_MAX_SEQ) {
            log.error("[customerNo][当日客户编号已用尽] prefix={}", prefix);
            throw new ServiceException(CustomerImportErrorCode.IMPORT_CUSTOMER_NO_EXHAUSTED);
        }
        return prefix + String.format("%04d", seq);
    }

    // ==================== 小工具 ====================

    private static Map<String, Object> sampleOf(CustomerImportRow row) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("row", row.getRowNo());
        map.put("name", row.getName());
        map.put("phone", row.getPhone());
        map.put("companyName", row.getCompanyName());
        map.put("projectName", row.getProjectName());
        map.put("deptName", row.getDeptName());
        map.put("status", row.getStatus());
        map.put("areaSize", row.getAreaSize());
        return map;
    }

    /** 从 Map 里按列名取值（PG 的列标签是小写，个别驱动会大写，忽略大小写更稳） */
    private static Object valueOf(Map<String, Object> map, String key) {
        Object value = map.get(key);
        if (value != null) {
            return value;
        }
        for (Map.Entry<String, Object> entry : map.entrySet()) {
            if (key.equalsIgnoreCase(entry.getKey())) {
                return entry.getValue();
            }
        }
        return null;
    }

    /** 落库异常 → 用户看得懂的一句话；索引名判断依据见 CustomerServiceImpl.isPhoneConflict */
    private static String reasonOf(Throwable e) {
        String msg = rootMessage(e);
        String lower = msg.toLowerCase(Locale.ROOT);
        if (lower.contains("uk_crm_customer_phone")) {
            return "手机号已被其他客户占用（同租户内手机号唯一），请确认是不是同一个人";
        }
        if (lower.contains("uk_crm_customer_no")) {
            return "客户编号冲突，这一行没写进去；重跑整份文件即可（已写入的不会重复）";
        }
        return "写入失败：" + msg;
    }

    private static String rootMessage(Throwable e) {
        Throwable cur = e;
        while (cur.getCause() != null && cur.getCause() != cur) {
            cur = cur.getCause();
        }
        String msg = cur.getMessage();
        if (msg == null) {
            return cur.getClass().getSimpleName();
        }
        msg = msg.replace('\n', ' ');
        return msg.length() <= 200 ? msg : msg.substring(0, 200) + "…";
    }

    /** prepare() 的产出：预检与执行共用 */
    private static class Prepared {
        private List<CustomerImportRow> rows;
        private final List<CustomerImportRow> valid = new ArrayList<>();
        private List<String> recognized;
        private List<String> unrecognized;
        private final List<String> tips = new ArrayList<>();
        private int invalidRows;
        private int duplicateRows;
        private int errorCount;
    }
}
