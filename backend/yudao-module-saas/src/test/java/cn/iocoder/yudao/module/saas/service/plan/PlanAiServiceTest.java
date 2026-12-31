/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.plan;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanAiDraftRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanItemDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanRoomDO;
import cn.iocoder.yudao.module.saas.dal.mysql.customer.CustomerMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanItemMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanRoomMapper;
import cn.iocoder.yudao.module.saas.framework.aiservice.config.AiServiceProperties;
import cn.iocoder.yudao.module.saas.framework.aiservice.core.AiServiceClient;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.JsonNode;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 方案页「AI 生成（调 A）」对接位集成测试（v1.2.0 B-1）。
 *
 * <p>用 JDK 内置 {@link HttpServer} 起一个真实 HTTP 的 mock A 服务（不引新依赖），
 * 验证：默认关闭不调 A；开启后按 A 侧契约调 orders/intake → orders/{id}/draft-plan；
 * 回填 plan_main.ai_ext_plan_id / ai_cover_url / ai_synced_at；已同步则复用；
 * 跨门店拒绝；A 返回未就绪 / HTTP 错误时诚实失败且不落库、不泄露 API Key。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PlanAiServiceTest {

    private static final Long OWN_DEPT = 10L;
    private static final Long OTHER_DEPT = 20L;
    private static final String API_KEY = "test-api-key-placeholder";

    @Mock
    private PlanMapper planMapper;
    @Mock
    private PlanRoomMapper planRoomMapper;
    @Mock
    private PlanItemMapper planItemMapper;
    @Mock
    private CustomerMapper customerMapper;

    private PlanAiService service;
    private AiServiceProperties props;
    private HttpServer server;
    private String baseUrl;

    private final List<RecordedRequest> requests = new CopyOnWriteArrayList<>();
    private final AtomicInteger failStatus = new AtomicInteger(0);
    private volatile String draftStatus = "ready";

    /** 记录 mock A 收到的请求，供断言契约字段 */
    private record RecordedRequest(String method, String path, String auth, String idempotencyKey, String body) {}

    @BeforeEach
    void setUp() {
        LoginUser user = new LoginUser();
        user.setId(99L);
        Map<String, String> info = new HashMap<>();
        info.put(LoginUser.INFO_KEY_DEPT_ID, String.valueOf(OWN_DEPT));
        user.setInfo(info);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, "", Collections.emptyList()));

        when(planMapper.selectById(1L)).thenReturn(plan(1L, OWN_DEPT, null));
        when(customerMapper.selectById(anyLong())).thenReturn(customer("大锅测试客户"));
        when(planRoomMapper.selectListByPlanId(anyLong())).thenReturn(List.of(room("客厅"), room("主卧")));
        when(planItemMapper.selectListByPlanId(anyLong())).thenReturn(List.of(new PlanItemDO()));

        props = new AiServiceProperties();
        props.setTimeoutSeconds(5);
        service = buildService(props);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        if (server != null) {
            server.stop(0);
            server = null;
        }
    }

    private PlanAiService buildService(AiServiceProperties p) {
        PlanAiService s = new PlanAiService();
        ReflectionTestUtils.setField(s, "planMapper", planMapper);
        ReflectionTestUtils.setField(s, "planRoomMapper", planRoomMapper);
        ReflectionTestUtils.setField(s, "planItemMapper", planItemMapper);
        ReflectionTestUtils.setField(s, "customerMapper", customerMapper);
        ReflectionTestUtils.setField(s, "aiServiceProperties", p);
        ReflectionTestUtils.setField(s, "aiServiceClient", new AiServiceClient(p));
        return s;
    }

    private void startMockA() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/orders/intake", ex -> handle(ex, body -> {
            if (failStatus.get() != 0) {
                return new Reply(failStatus.get(), "{\"code\":\"FORBIDDEN\",\"message\":\"key lacks scope\"}");
            }
            return new Reply(200, "{\"orderId\":\"ord-1\",\"status\":\"draft\"}");
        }));
        server.createContext("/api/orders/ord-1/draft-plan", ex -> handle(ex, body -> {
            if ("generating".equals(draftStatus)) {
                return new Reply(200, "{\"orderId\":\"ord-1\",\"planId\":null,\"status\":\"generating\",\"deduped\":false}");
            }
            return new Reply(200, "{\"orderId\":\"ord-1\",\"planId\":\"ext-plan-1\",\"status\":\"ready\",\"deduped\":false}");
        }));
        server.createContext("/api/plans/ext-plan-1", ex -> handle(ex, body ->
                new Reply(200, "{\"id\":\"ext-plan-1\",\"pages\":[{\"type\":\"cover\",\"imageUrl\":\"http://a.example/cover.png\"}]}")));
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/";
    }

    private record Reply(int status, String json) {}

    private void handle(HttpExchange ex, Function<String, Reply> action) throws IOException {
        String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        requests.add(new RecordedRequest(ex.getRequestMethod(), ex.getRequestURI().getPath(),
                ex.getRequestHeaders().getFirst("Authorization"),
                ex.getRequestHeaders().getFirst("X-Idempotency-Key"), body));
        Reply reply = action.apply(body);
        byte[] bytes = reply.json().getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json");
        ex.sendResponseHeaders(reply.status(), bytes.length);
        ex.getResponseBody().write(bytes);
        ex.close();
    }

    private void enable() throws IOException {
        startMockA();
        props.setBaseUrl(baseUrl); // 故意带尾部斜杠，验证规范化
        props.setApiKey(API_KEY);
        props.setWebBaseUrl("http://a-web.example/");
    }

    @Test
    @DisplayName("默认关闭：未配置 AISERVICE_BASE_URL / API_KEY 时状态 enabled=false，调用走 PLAN_AI_DISABLED 且不落库")
    void disabledByDefault() {
        assertFalse(service.getStatus().getEnabled());
        assertNull(service.getStatus().getWebBaseUrl());

        ServiceException ex = assertThrows(ServiceException.class, () -> service.generateAiDraft(1L));
        assertEquals(PLAN_AI_DISABLED.getCode(), ex.getCode());
        verify(planMapper, never()).updateAiSync(anyLong(), anyString(), any(), any());
    }

    @Test
    @DisplayName("只配 base-url 缺 api-key 仍视为关闭")
    void missingApiKeyStaysDisabled() {
        props.setBaseUrl("http://127.0.0.1:1");
        assertFalse(props.isConfigured());
        assertFalse(service.getStatus().getEnabled());
    }

    @Test
    @DisplayName("开启后：按 A 契约调 intake → draft-plan，回填 ai_ext_plan_id / ai_cover_url / ai_synced_at")
    void generateAiDraft_success() throws IOException {
        enable();
        assertTrue(service.getStatus().getEnabled());
        assertEquals("http://a-web.example", service.getStatus().getWebBaseUrl());

        PlanAiDraftRespVO vo = service.generateAiDraft(1L);

        assertEquals(1L, vo.getPlanId());
        assertEquals("ext-plan-1", vo.getAiExtPlanId());
        assertEquals("http://a.example/cover.png", vo.getAiCoverUrl());
        assertNotNull(vo.getAiSyncedAt());
        assertEquals("http://a-web.example/plan?id=ext-plan-1&source=oss", vo.getAiWebUrl());
        assertFalse(vo.getReused());

        // 契约断言：鉴权头、幂等键、来源标识、只传摘要原文（不含手机号）
        assertEquals(3, requests.size());
        RecordedRequest intake = requests.get(0);
        assertEquals("POST", intake.method());
        assertEquals("/api/orders/intake", intake.path());
        assertEquals("Bearer " + API_KEY, intake.auth());
        assertEquals("oss-plan-ai:1", intake.idempotencyKey());
        JsonNode intakeBody = JsonUtils.parseTree(intake.body());
        assertEquals("oss", intakeBody.get("source").asText());
        assertEquals("plan:1", intakeBody.get("sourceRef").asText());
        assertEquals("oss-plan-ai:1", intakeBody.get("clientRequestId").asText());
        String rawInput = intakeBody.get("rawInput").asText();
        assertTrue(rawInput.length() >= 10 && rawInput.length() <= 4000, "rawInput 需满足 A 的 10–4000 字约束");
        assertTrue(rawInput.contains("大锅测试客户"));
        assertTrue(rawInput.contains("客厅、主卧"));
        assertFalse(rawInput.contains("手机号"), "不应携带客户手机号");

        RecordedRequest draft = requests.get(1);
        assertEquals("/api/orders/ord-1/draft-plan", draft.path());
        assertEquals("Bearer " + API_KEY, draft.auth());

        RecordedRequest planDetail = requests.get(2);
        assertEquals("GET", planDetail.method());
        assertEquals("/api/plans/ext-plan-1", planDetail.path());

        verify(planMapper).updateAiSync(eq(1L), eq("ext-plan-1"), eq("http://a.example/cover.png"), any(LocalDateTime.class));
    }

    @Test
    @DisplayName("已回填 A 方案 id 的方案再次点击：复用结果，不再调 A、不再更新")
    void generateAiDraft_reusesExisting() throws IOException {
        enable();
        PlanDO synced = plan(1L, OWN_DEPT, null);
        synced.setAiExtPlanId("ext-plan-old");
        synced.setAiCoverUrl("http://a.example/old.png");
        synced.setAiSyncedAt(LocalDateTime.of(2026, 12, 31, 10, 0));
        when(planMapper.selectById(1L)).thenReturn(synced);

        PlanAiDraftRespVO vo = service.generateAiDraft(1L);

        assertTrue(vo.getReused());
        assertEquals("ext-plan-old", vo.getAiExtPlanId());
        assertEquals("http://a-web.example/plan?id=ext-plan-old&source=oss", vo.getAiWebUrl());
        assertTrue(requests.isEmpty());
        verify(planMapper, never()).updateAiSync(anyLong(), anyString(), any(), any());
    }

    @Test
    @DisplayName("跨门店方案调用：PLAN_NO_PERMISSION，不调 A 不落库")
    void generateAiDraft_crossDeptForbidden() throws IOException {
        enable();
        when(planMapper.selectById(1L)).thenReturn(plan(1L, OTHER_DEPT, null));

        ServiceException ex = assertThrows(ServiceException.class, () -> service.generateAiDraft(1L));
        assertEquals(PLAN_NO_PERMISSION.getCode(), ex.getCode());
        assertTrue(requests.isEmpty());
        verify(planMapper, never()).updateAiSync(anyLong(), anyString(), any(), any());
    }

    @Test
    @DisplayName("模板方案不支持 AI 生成")
    void templateUnsupported() throws IOException {
        enable();
        PlanDO tpl = plan(1L, OWN_DEPT, null);
        tpl.setIsTemplate(true);
        when(planMapper.selectById(1L)).thenReturn(tpl);

        ServiceException ex = assertThrows(ServiceException.class, () -> service.generateAiDraft(1L));
        assertEquals(PLAN_AI_TEMPLATE_UNSUPPORTED.getCode(), ex.getCode());
        assertTrue(requests.isEmpty());
    }

    @Test
    @DisplayName("A 返回 generating：报未就绪业务错误，不落库")
    void draftNotReady() throws IOException {
        enable();
        draftStatus = "generating";

        ServiceException ex = assertThrows(ServiceException.class, () -> service.generateAiDraft(1L));
        assertEquals(PLAN_AI_DRAFT_NOT_READY.getCode(), ex.getCode());
        assertTrue(ex.getMessage().contains("generating"));
        verify(planMapper, never()).updateAiSync(anyLong(), anyString(), any(), any());
    }

    @Test
    @DisplayName("A 返回 403：PLAN_AI_CALL_FAILED，消息带状态与短提示，不泄露 API Key")
    void upstreamHttpError() throws IOException {
        enable();
        failStatus.set(403);

        ServiceException ex = assertThrows(ServiceException.class, () -> service.generateAiDraft(1L));
        assertEquals(PLAN_AI_CALL_FAILED.getCode(), ex.getCode());
        assertTrue(ex.getMessage().contains("HTTP 403"));
        assertTrue(ex.getMessage().contains("key lacks scope"));
        assertFalse(ex.getMessage().contains(API_KEY), "错误消息不得包含 API Key");
        verify(planMapper, never()).updateAiSync(anyLong(), anyString(), any(), any());
    }

    @Test
    @DisplayName("封面提取：顶层 coverUrl 与封面页 imageUrl 两种形态")
    void extractCoverUrlShapes() {
        assertEquals("http://a/c.png", AiServiceClient.extractCoverUrl(
                JsonUtils.parseTree("{\"coverUrl\":\"http://a/c.png\"}")));
        assertEquals("http://a/p.png", AiServiceClient.extractCoverUrl(
                JsonUtils.parseTree("{\"pages\":[{\"type\":\"summary\"},{\"type\":\"cover\",\"imageUrl\":\"http://a/p.png\"}]}")));
        assertNull(AiServiceClient.extractCoverUrl(
                JsonUtils.parseTree("{\"pages\":[{\"type\":\"cover\"}]}")));
        assertNull(AiServiceClient.extractCoverUrl(null));
    }

    private static PlanDO plan(Long id, Long deptId, String aiExtPlanId) {
        PlanDO p = new PlanDO();
        p.setId(id);
        p.setDeptId(deptId);
        p.setCustomerId(88L);
        p.setName("大锅样板间全屋智能方案");
        p.setPlanNo("P20261231001");
        p.setProjectName("大锅样板间");
        p.setDescription("三室两厅，需要全屋灯光与窗帘联动");
        p.setIsTemplate(false);
        p.setAiExtPlanId(aiExtPlanId);
        return p;
    }

    private static CustomerDO customer(String name) {
        CustomerDO c = new CustomerDO();
        c.setId(88L);
        c.setName(name);
        return c;
    }

    private static PlanRoomDO room(String name) {
        PlanRoomDO r = new PlanRoomDO();
        r.setName(name);
        return r;
    }
}
