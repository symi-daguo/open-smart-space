/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.ocr;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.module.saas.dal.dataobject.finance.OcrRecordDO;
import cn.iocoder.yudao.module.saas.dal.mysql.finance.OcrRecordMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static cn.iocoder.yudao.module.saas.finance.FinanceErrorCode.OCR_RECORD_DEPT_NO_PERMISSION;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

/**
 * OCR 票据记录直链读取的部门归属校验回归测试。
 *
 * <p>不连库、不起 Spring：登录人挂 10 号部门；跨门店 / 空部门记录走业务错误码
 * {@code OCR_RECORD_DEPT_NO_PERMISSION}，同部门放行，不存在返回 404 业务异常。</p>
 */
@ExtendWith(MockitoExtension.class)
class OcrScopeGuardTest {

    private static final Long OWN_DEPT = 10L;
    private static final Long OTHER_DEPT = 20L;

    @Mock
    private OcrRecordMapper ocrRecordMapper;

    @InjectMocks
    private OcrServiceImpl service;

    @BeforeEach
    void setUpSecurityContext() {
        LoginUser user = new LoginUser();
        user.setId(99L);
        Map<String, String> info = new HashMap<>();
        info.put(LoginUser.INFO_KEY_DEPT_ID, String.valueOf(OWN_DEPT));
        user.setInfo(info);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, "", Collections.emptyList()));
    }

    @AfterEach
    void tearDownSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private static OcrRecordDO record(Long id, Long deptId) {
        OcrRecordDO r = new OcrRecordDO();
        r.setId(id);
        r.setDeptId(deptId);
        return r;
    }

    @Test
    @DisplayName("get：跨门店 OCR 记录直读 → 抛 OCR_RECORD_DEPT_NO_PERMISSION")
    void get_crossDept_forbidden() {
        when(ocrRecordMapper.selectById(201L)).thenReturn(record(201L, OTHER_DEPT));

        ServiceException ex = assertThrows(ServiceException.class, () -> service.get(201L));
        assertEquals(OCR_RECORD_DEPT_NO_PERMISSION.getCode(), ex.getCode());
    }

    @Test
    @DisplayName("get：空部门历史记录 → 非超管拒绝")
    void get_nullDept_forbidden() {
        when(ocrRecordMapper.selectById(301L)).thenReturn(record(301L, null));

        ServiceException ex = assertThrows(ServiceException.class, () -> service.get(301L));
        assertEquals(OCR_RECORD_DEPT_NO_PERMISSION.getCode(), ex.getCode());
    }

    @Test
    @DisplayName("get：同部门记录正常返回")
    void get_sameDept_allowed() {
        OcrRecordDO mine = record(101L, OWN_DEPT);
        when(ocrRecordMapper.selectById(101L)).thenReturn(mine);

        assertSame(mine, service.get(101L));
    }

    @Test
    @DisplayName("get：记录不存在 → 业务 404 异常，不裸抛 500")
    void get_notExists_throwsBusinessError() {
        when(ocrRecordMapper.selectById(404L)).thenReturn(null);
        assertThrows(ServiceException.class, () -> service.get(404L));
    }
}
