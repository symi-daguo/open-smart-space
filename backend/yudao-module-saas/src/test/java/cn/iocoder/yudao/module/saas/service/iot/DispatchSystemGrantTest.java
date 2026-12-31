/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DispatchReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.SceneDO;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.DeviceMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.DispatchMapper;
import cn.iocoder.yudao.module.saas.service.iot.ha.HaServiceClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static cn.iocoder.yudao.module.saas.iot.IotErrorCode.GRANT_NO_CONTROL;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

/**
 * 系统下发单测：场景创建人的实例控制权被回收后，定时任务必须停止下发。
 *
 * <p>这条路径没有登录人，原先 dispatchBySystem 完全不校验授权；
 * 修复后按场景 creator 判定，避免「授权回收了，自动场景还在发命令」。
 */
@ExtendWith(MockitoExtension.class)
class DispatchSystemGrantTest {

    @Mock
    private DispatchMapper dispatchMapper;
    @Mock
    private SceneService sceneService;
    @Mock
    private HaServiceClient haServiceClient;
    @Mock
    private DeviceMapper deviceMapper;
    @Mock
    private InstanceGrantService instanceGrantService;

    @InjectMocks
    private DispatchServiceImpl dispatchService;

    @Test
    void systemDispatchRejectedWhenCreatorGrantRevoked() {
        SceneDO scene = new SceneDO();
        scene.setId(1L);
        scene.setCreator("99");
        scene.setStatus(1);
        when(sceneService.getScene(1L)).thenReturn(scene);
        when(instanceGrantService.canControl(99L, 10L)).thenReturn(false);

        DispatchReqVO reqVO = new DispatchReqVO();
        reqVO.setSceneId(1L);
        reqVO.setInstanceId(10L);

        ServiceException ex = assertThrows(ServiceException.class, () -> dispatchService.dispatchBySystem(reqVO));
        assertEquals(GRANT_NO_CONTROL.getCode(), ex.getCode());
    }

}
