/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.customer;

import cn.hutool.core.bean.BeanUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.http.HttpUtils;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerDO;
import cn.iocoder.yudao.module.saas.enums.CustomerImportErrorCode;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.PrintWriter;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 客户导出（CSV）
 *
 * 导出的是「当前筛选结果」而不是全表：列表页筛了「示例门店 + 意向客户」再点导出，
 * 拿到的必须是那批人，否则业务员还得自己再筛一遍 Excel。
 *
 * 三个格式决定：
 *   1. 门店写名称不写 id（id 是各租户自增的，换个库就对不上，而且人看不懂）；
 *   2. 必须带 UTF-8 BOM，否则 Excel 双击打开中文全是乱码；
 *   3. 流式写：5 万行拼成一个大 StringBuilder 会瞬时占几十 MB 堆，几个人同时导就 GC 抖动。
 *
 * 后 4 列（客户编号 / 归属业务员 / 客户池 / 创建时间）是只读信息：
 * 导入侧不认识这几列，会当「未识别列」忽略 —— 客户改完文件导回来不会因此报错。
 */
@Service
@Slf4j
public class CustomerExportService {

    /**
     * 导出行数上限
     *
     * 超过就报错让用户先筛选，而不是「先导出来再说」：同步导出 5 万行已经要几秒，
     * 20 万行会把 HTTP 连接和数据库都拖住，这种量级应该走异步任务。
     */
    private static final int MAX_EXPORT_ROWS = 50_000;

    /**
     * 每页查询条数
     *
     * 取 200 是因为 PageParam 的 @Max(200) 就是内部约定的上限；
     * 这里不走 HTTP 参数校验，但按同一个数量级取，不会踩到任何分页保护。
     */
    private static final int FETCH_SIZE = 200;

    private static final String[] HEADERS = {
            "客户姓名", "公司名称", "项目名称", "联系电话", "所属门店", "客户状态", "客户级别",
            "房屋面积", "房屋户型", "省市区编码", "详细地址", "施工阶段", "客户需求", "备注",
            "下次跟进时间", "客户编号", "归属业务员", "客户池", "创建时间"
    };

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final DateTimeFormatter FILE_DATE = DateTimeFormatter.ofPattern("yyyyMMdd");

    @Resource
    private CustomerService customerService;
    @Resource
    private DeptApi deptApi;

    /**
     * 按列表页同样的筛选条件导出
     *
     * @param reqVO 复用列表的分页请求（name/phone/projectName/status/ownerId/poolStatus/deptId/跟进时间），
     *              里面的 pageNo/pageSize 会被覆盖；deptId 会被 CustomerServiceImpl 收束成
     *              「当前登录人真正能看的范围」，所以导出不会比列表多看到别的门店
     */
    public void export(CustomerPageReqVO reqVO, HttpServletResponse response) throws IOException {
        long start = System.currentTimeMillis();

        // 先数再决定导不导：查出来再判断意味着这 20 万行已经进内存了，那正是要避免的事
        long total = count(reqVO);
        if (total > MAX_EXPORT_ROWS) {
            throw new ServiceException(CustomerImportErrorCode.EXPORT_TOO_MANY_ROWS.getCode(),
                    String.format(CustomerImportErrorCode.EXPORT_TOO_MANY_ROWS.getMsg(), total));
        }
        if (total == 0) {
            // 0 条也照常输出一个只有表头的文件：前端拿到的是文件而不是一个错误弹窗
            log.info("[export][筛选条件下没有客户，只输出表头]");
        }

        // 门店名与业务员名必须先查完再开写：一旦往 response 写了字节，后面抛异常就来不及返回 JSON 错误
        response.setCharacterEncoding("UTF-8");
        response.setContentType("text/csv;charset=UTF-8");
        response.addHeader("Content-Disposition",
                "attachment;filename=" + HttpUtils.encodeUtf8(buildFilename()));
        PrintWriter writer = response.getWriter();
        writer.write('\uFEFF');
        writeRow(writer, HEADERS);

        CustomerPageReqVO query = BeanUtil.copyProperties(reqVO, CustomerPageReqVO.class);
        query.setPageSize(FETCH_SIZE);
        long written = 0;
        int pageNo = 1;
        // 门店 id → 名称：边翻页边补，只对「本页新出现的 id」查一次，凭这几十个门店
        // 全表预扫一遍反而要多翻好几页
        Map<Long, String> deptNames = new HashMap<>();
        while (written < total) {
            query.setPageNo(pageNo);
            PageResult<CustomerDO> page = customerService.getCustomerPage(query);
            List<CustomerDO> list = page.getList();
            if (list == null || list.isEmpty()) {
                break;
            }
            Map<Long, String> ownerNames = loadOwnerNames(list);
            ensureDeptNames(deptNames, list);
            for (CustomerDO customer : list) {
                writeRow(writer, toRow(customer, deptNames, ownerNames));
            }
            written += list.size();
            if (list.size() < FETCH_SIZE) {
                break;
            }
            pageNo++;
        }
        writer.flush();
        log.info("[export][导出 {} 条客户，耗时 {}ms，筛选条件：name={} status={} deptId={} ownerId={}]",
                written, System.currentTimeMillis() - start, reqVO.getName(), reqVO.getStatus(),
                reqVO.getDeptId(), reqVO.getOwnerId());
    }

    // ==================== 查询 ====================

    /** 只取总数：pageSize=1 让分页插件只跑 count + 一行数据 */
    private long count(CustomerPageReqVO reqVO) {
        CustomerPageReqVO probe = BeanUtil.copyProperties(reqVO, CustomerPageReqVO.class);
        probe.setPageNo(1);
        probe.setPageSize(1);
        PageResult<CustomerDO> page = customerService.getCustomerPage(probe);
        return page.getTotal() == null ? 0L : page.getTotal();
    }

    /**
     * 把本页里「还没查到名字」的门店 id 补进 map
     *
     * 走 system 模块的 DeptApi 而不是自己写 SQL 查 system_dept：
     * 部门是 system 模块的表，跨模块只应该通过 API 读，跟着框架换表结构也不会漏改。
     *
     * 查不到就留空、不抛异常：导出 5 万行不该因为一个门店名翻译失败而整份失败，
     * 「所属门店」空着客户也知道是哪个门店（筛选条件里写着）。
     */
    private void ensureDeptNames(Map<Long, String> deptNames, List<CustomerDO> list) {
        Set<Long> missing = new LinkedHashSet<>();
        for (CustomerDO customer : list) {
            if (customer.getDeptId() != null && !deptNames.containsKey(customer.getDeptId())) {
                missing.add(customer.getDeptId());
            }
        }
        if (missing.isEmpty()) {
            return;
        }
        try {
            List<DeptRespDTO> depts = deptApi.getDeptList(missing);
            if (depts == null) {
                return;
            }
            for (DeptRespDTO dept : depts) {
                if (dept.getId() != null) {
                    deptNames.put(dept.getId(), dept.getName());
                }
            }
            // 查不到的也记成 null，避免每页都为一个不存在的 id 重查一次
            for (Long id : missing) {
                deptNames.putIfAbsent(id, null);
            }
        } catch (Exception e) {
            log.warn("[ensureDeptNames] 门店名称查询失败，导出文件里「所属门店」列留空", e);
            for (Long id : missing) {
                deptNames.putIfAbsent(id, null);
            }
        }
    }

    /** 归属业务员：一次查整页，避免 N+1；查不到的 id 前端显示为空 */
    private Map<Long, String> loadOwnerNames(List<CustomerDO> list) {
        Set<Long> ownerIds = new LinkedHashSet<>();
        for (CustomerDO customer : list) {
            if (customer.getOwnerId() != null) {
                ownerIds.add(customer.getOwnerId());
            }
        }
        if (ownerIds.isEmpty()) {
            return Map.of();
        }
        return customerService.getUserNicknameMap(ownerIds);
    }

    // ==================== 行 → 单元格 ====================

    private String[] toRow(CustomerDO customer, Map<Long, String> deptNames, Map<Long, String> ownerNames) {
        String[] cells = new String[HEADERS.length];
        cells[0] = customer.getName();
        cells[1] = customer.getCompanyName();
        cells[2] = customer.getProjectName();
        cells[3] = customer.getPhone();
        cells[4] = customer.getDeptId() == null ? null : deptNames.get(customer.getDeptId());
        cells[5] = statusText(customer.getStatus());
        cells[6] = customer.getLevel() == null ? null : String.valueOf(customer.getLevel());
        cells[7] = area(customer.getAreaSize());
        cells[8] = customer.getHouseType();
        cells[9] = customer.getRegionCode();
        cells[10] = customer.getAddress();
        cells[11] = customer.getStage();
        cells[12] = customer.getDemand();
        cells[13] = customer.getRemark();
        cells[14] = time(customer.getNextFollowTime());
        cells[15] = customer.getCustomerNo();
        cells[16] = customer.getOwnerId() == null ? null : ownerNames.get(customer.getOwnerId());
        cells[17] = poolText(customer.getPoolStatus());
        cells[18] = time(customer.getCreateTime());
        return cells;
    }

    /** 状态写中文：导入侧认「意向客户」也认 2，写中文客户在 Excel 里看得懂 */
    private static String statusText(Integer status) {
        if (status == null) {
            return null;
        }
        switch (status) {
            case 1:
                return "资源客户";
            case 2:
                return "意向客户";
            case 3:
                return "签约客户";
            case 4:
                return "流失";
            default:
                return String.valueOf(status);
        }
    }

    private static String poolText(Integer poolStatus) {
        if (poolStatus == null) {
            return null;
        }
        return poolStatus == 2 ? "公海" : "私海";
    }

    /** 面积固定两位纯数字：toPlainString 而不是 toString（后者会输出 1E+2 这种科学计数法） */
    private static String area(BigDecimal value) {
        return value == null ? null : value.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private static String time(LocalDateTime value) {
        return value == null ? null : value.format(DATE_TIME);
    }

    // ==================== CSV 写出 ====================

    /** 写一行（单元格在这里统一转义），换行用 \n，和导入模板保持一致 */
    private void writeRow(PrintWriter writer, String[] cells) {
        for (int i = 0; i < cells.length; i++) {
            if (i > 0) {
                writer.write(',');
            }
            writer.write(csv(cells[i]));
        }
        writer.write('\n');
    }

    /**
     * CSV 转义（RFC 4180，不引依赖自己实现）
     *
     * 字段里有 逗号 / 双引号 / 换行 / 回车 时整体包双引号，内部双引号加倍；
     * 首字符是空格或制表符也包引号，否则某些 Excel 版本会把前导空格吃掉。
     * 这里刻意不 trim：客户名里的空格是数据的一部分，导出侧擅自 trim 会让往返对不上。
     */
    private static String csv(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        boolean needQuote = false;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == ',' || c == '"' || c == '\n' || c == '\r') {
                needQuote = true;
                break;
            }
        }
        if (!needQuote) {
            char head = value.charAt(0);
            needQuote = head == ' ' || head == '\t';
        }
        if (!needQuote) {
            return value;
        }
        return '"' + value.replace("\"", "\"\"") + '"';
    }

    private static String buildFilename() {
        return "客户_" + LocalDate.now().format(FILE_DATE) + ".csv";
    }
}
