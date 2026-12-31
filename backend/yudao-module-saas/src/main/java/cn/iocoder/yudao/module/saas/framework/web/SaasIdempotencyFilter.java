/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.framework.web;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.saas.dal.dataobject.idempotency.SaasIdempotencyRecordDO;
import cn.iocoder.yudao.module.saas.dal.mysql.idempotency.SaasIdempotencyRecordMapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * 关键写接口幂等过滤器。
 *
 * <p><b>覆盖范围</b>：仅拦截 {@code /admin-api/saas/} 下的 POST / PUT / DELETE；
 * 幂等键优先取请求头 {@code X-Request-Id}，其次取 {@code Idempotency-Key}，
 * 且必须匹配 {@code ^[A-Za-z0-9_-]{1,64}$}；未带 / 不合法 / multipart / 超长请求直接放行。
 *
 * <p><b>判定规则</b>（Redis 24h 为主，DB 兜底）：
 * <ul>
 *   <li>同 key + 同请求体哈希：回放已存的成功响应；</li>
 *   <li>同 key + 不同请求体哈希：业务码 409，拒绝复用同一个幂等键；</li>
 *   <li>请求处理中（锁未释放）：业务码 409 处理中；</li>
 *   <li>业务失败 / 抛异常：不落 DB 记录，只清掉处理中锁，允许下一次重试重新提交。</li>
 * </ul>
 *
 * <p><b>顺序</b>：排在 Spring Security 之后，确保能拿到登录用户编号；
 * multipart 上传不读取请求体、不消费表单参数，避免把上传流读掉。
 */
@Slf4j
@Component
@Order(Ordered.LOWEST_PRECEDENCE - 100)
public class SaasIdempotencyFilter extends OncePerRequestFilter {

    private static final String HEADER_REQUEST_ID = "X-Request-Id";
    private static final String HEADER_IDEMPOTENCY_KEY = "Idempotency-Key";
    private static final String ADMIN_SAAS_PREFIX = "/admin-api/saas/";
    private static final String REDIS_PREFIX = "saas:idem:";
    private static final String LOCK_PREFIX = "saas:idem:lock:";
    private static final Duration TTL_RECORD = Duration.ofHours(24);
    private static final Duration TTL_LOCK = Duration.ofSeconds(60);
    /** 请求体上限 2MB；超出不做幂等约束，直接放行 */
    private static final long MAX_CONTENT_LENGTH = 2L * 1024 * 1024;
    /** 回放响应体上限 256KB；超出不缓存，避免大响应把 Redis / 表撑爆 */
    private static final int MAX_RESPONSE_BODY = 256 * 1024;
    private static final Pattern KEY_PATTERN = Pattern.compile("^[A-Za-z0-9_-]{1,64}$");

    @Resource
    private StringRedisTemplate stringRedisTemplate;
    @Resource
    private SaasIdempotencyRecordMapper recordMapper;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String method = request.getMethod();
        String uri = request.getRequestURI();
        if (!isWriteMethod(method) || uri == null || !uri.startsWith(ADMIN_SAAS_PREFIX)) {
            chain.doFilter(request, response);
            return;
        }

        String idemKey = firstNonBlank(request.getHeader(HEADER_REQUEST_ID), request.getHeader(HEADER_IDEMPOTENCY_KEY));
        if (idemKey == null || !KEY_PATTERN.matcher(idemKey).matches()) {
            chain.doFilter(request, response);
            return;
        }

        String contentType = request.getContentType();
        boolean multipart = contentType != null && contentType.toLowerCase().startsWith("multipart/");
        if (multipart || request.getContentLengthLong() > MAX_CONTENT_LENGTH) {
            chain.doFilter(request, response);
            return;
        }

        Long tenantId = TenantContextHolder.getTenantId();
        Long loginUserId = SecurityFrameworkUtils.getLoginUserId();
        long userId = loginUserId == null ? 0L : loginUserId;

        byte[] bodyBytes = readBodyBytes(request);
        String bodyHash = sha256Hex(method + "\n" + uri + "\n" + new String(bodyBytes, StandardCharsets.UTF_8));

        String recordKey = buildKey(REDIS_PREFIX, tenantId, userId, idemKey);
        String lockKey = buildKey(LOCK_PREFIX, tenantId, userId, idemKey);

        // 1. Redis 记录命中：同哈希回放，不同哈希 409
        RecordEntry entry = loadFromRedis(recordKey);
        if (entry == null) {
            // 2. Redis 未命中 → DB 兜底；哈希相同且响应非空则回放并回填 Redis
            entry = loadFromDb(tenantId, userId, idemKey);
            if (entry != null) {
                if (Objects.equals(entry.getBodyHash(), bodyHash)
                        && entry.getResponseBody() != null && !entry.getResponseBody().isBlank()) {
                    saveRedis(recordKey, entry);
                } else {
                    writeConflict(response, "请求编号已被用于不同内容的请求，已拒绝");
                    return;
                }
            }
        }

        if (entry != null) {
            if (entry.isProcessing()) {
                writeConflict(response, "相同请求编号的请求正在处理中，请稍后重试");
                return;
            }
            if (!Objects.equals(entry.getBodyHash(), bodyHash)) {
                writeConflict(response, "请求编号已被用于不同内容的请求，已拒绝");
                return;
            }
            replay(response, entry);
            return;
        }

        // 3. 抢占处理中锁（NX 60s）。Redis 不可用时记 warn，不加锁继续，由 DB 兜底
        boolean locked = tryLock(lockKey);
        if (!locked) {
            writeConflict(response, "相同请求编号的请求正在处理中，请稍后重试");
            return;
        }

        // 4. 包响应缓存执行业务；成功才落记录，失败清锁不落库
        ContentCachingResponseWrapper wrapper = new ContentCachingResponseWrapper(response);
        try {
            chain.doFilter(request, wrapper);
            int httpStatus = wrapper.getStatus();
            String respBody = readCachedBody(wrapper);
            if (isSuccess(httpStatus, respBody)) {
                RecordEntry done = RecordEntry.done(bodyHash, method, uri, httpStatus, respBody);
                saveRedis(recordKey, done);
                saveDb(tenantId, userId, idemKey, method, uri, bodyHash, httpStatus, respBody);
            } else {
                clearRedis(recordKey, lockKey);
            }
        } catch (Exception ex) {
            clearRedis(recordKey, lockKey);
            throw ex instanceof ServletException ? (ServletException) ex : new ServletException(ex);
        } finally {
            wrapper.copyBodyToResponse();
        }
    }

    // ==================== 内部工具 ====================

    private static boolean isWriteMethod(String method) {
        return "POST".equalsIgnoreCase(method) || "PUT".equalsIgnoreCase(method)
                || "DELETE".equalsIgnoreCase(method);
    }

    private static String buildKey(String prefix, Long tenantId, long userId, String idemKey) {
        return prefix + (tenantId == null ? 0L : tenantId) + ":" + userId + ":" + idemKey;
    }

    private RecordEntry loadFromRedis(String recordKey) {
        try {
            String json = stringRedisTemplate.opsForValue().get(recordKey);
            if (json == null || json.isBlank()) {
                return null;
            }
            return JsonUtils.parseObject(json, RecordEntry.class);
        } catch (RuntimeException e) {
            log.warn("[loadFromRedis][读取幂等记录失败，降级查 DB] key={}", recordKey, e);
            return null;
        }
    }

    private RecordEntry loadFromDb(Long tenantId, Long userId, String idemKey) {
        try {
            SaasIdempotencyRecordDO record = recordMapper.selectActiveByKey(tenantId, userId, idemKey);
            if (record == null) {
                return null;
            }
            return RecordEntry.restore(record.getBodyHash(), record.getMethod(), record.getPath(),
                    record.getResponseCode(), record.getResponseBody());
        } catch (RuntimeException e) {
            log.warn("[loadFromDb][查询幂等记录失败] tenantId={} userId={} key={}", tenantId, userId, idemKey, e);
            return null;
        }
    }

    private void saveRedis(String recordKey, RecordEntry entry) {
        try {
            stringRedisTemplate.opsForValue().set(recordKey, JsonUtils.toJsonString(entry), TTL_RECORD);
        } catch (RuntimeException e) {
            log.warn("[saveRedis][写 Redis 失败，不影响本次业务] key={}", recordKey, e);
        }
    }

    private boolean tryLock(String lockKey) {
        try {
            Boolean locked = stringRedisTemplate.opsForValue().setIfAbsent(lockKey, "1", TTL_LOCK);
            return Boolean.TRUE.equals(locked);
        } catch (RuntimeException e) {
            log.warn("[tryLock][Redis 不可用，跳过处理中锁] key={}", lockKey, e);
            return true;
        }
    }

    private void clearRedis(String recordKey, String lockKey) {
        try {
            stringRedisTemplate.delete(recordKey);
            stringRedisTemplate.delete(lockKey);
        } catch (RuntimeException e) {
            log.warn("[clearRedis][清理幂等记录失败] recordKey={} lockKey={}", recordKey, lockKey, e);
        }
    }

    private void saveDb(Long tenantId, Long userId, String idemKey, String method, String path,
                        String bodyHash, int httpStatus, String respBody) {
        try {
            SaasIdempotencyRecordDO record = new SaasIdempotencyRecordDO();
            record.setIdemKey(idemKey);
            record.setUserId(userId);
            record.setMethod(method);
            record.setPath(path);
            record.setBodyHash(bodyHash);
            record.setResponseCode(httpStatus);
            record.setResponseBody(truncateBody(respBody));
            record.setExpireTime(LocalDateTime.now().plus(TTL_RECORD));
            recordMapper.insert(record);
        } catch (DuplicateKeyException e) {
            // 唯一索引冲突：并发同 key 后到的那条，更新已有记录的响应与过期时间
            recordMapper.update(null, new LambdaUpdateWrapper<SaasIdempotencyRecordDO>()
                    .eq(SaasIdempotencyRecordDO::getTenantId, tenantId)
                    .eq(SaasIdempotencyRecordDO::getUserId, userId)
                    .eq(SaasIdempotencyRecordDO::getIdemKey, idemKey)
                    .set(SaasIdempotencyRecordDO::getMethod, method)
                    .set(SaasIdempotencyRecordDO::getPath, path)
                    .set(SaasIdempotencyRecordDO::getBodyHash, bodyHash)
                    .set(SaasIdempotencyRecordDO::getResponseCode, httpStatus)
                    .set(SaasIdempotencyRecordDO::getResponseBody, truncateBody(respBody))
                    .set(SaasIdempotencyRecordDO::getExpireTime, LocalDateTime.now().plus(TTL_RECORD)));
        } catch (RuntimeException e) {
            log.warn("[saveDb][写幂等记录失败] tenantId={} userId={} key={}", tenantId, userId, idemKey, e);
        }
    }

    private void replay(HttpServletResponse response, RecordEntry entry) throws IOException {
        int httpStatus = entry.getResponseCode() == null ? HttpServletResponse.SC_OK : entry.getResponseCode();
        response.setStatus(httpStatus);
        response.setContentType("application/json;charset=UTF-8");
        String body = entry.getResponseBody() == null ? "{}" : entry.getResponseBody();
        response.getWriter().write(body);
    }

    /** 业务响应 HTTP 状态仍 200，409 走 CommonResult.code，不另外改 HTTP 状态码 */
    private void writeConflict(HttpServletResponse response, String msg) throws IOException {
        CommonResult<Void> result = CommonResult.error(409, msg);
        response.setStatus(HttpServletResponse.SC_OK);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(JsonUtils.toJsonString(result));
    }

    /** 业务成功口径：HTTP 2xx 且响应 JSON 的 code 为 0；解析不出来按失败处理 */
    private static boolean isSuccess(int httpStatus, String respBody) {
        if (httpStatus < 200 || httpStatus >= 300) {
            return false;
        }
        if (respBody == null || respBody.isBlank()) {
            return true;
        }
        try {
            var node = JsonUtils.parseTree(respBody);
            if (node == null || !node.has("code")) {
                return true;
            }
            return CommonResult.isSuccess(node.get("code").asInt());
        } catch (RuntimeException e) {
            return true;
        }
    }

    private static byte[] readBodyBytes(HttpServletRequest request) throws IOException {
        byte[] body = request.getInputStream().readAllBytes();
        return body == null ? new byte[0] : body;
    }

    private static String readCachedBody(ContentCachingResponseWrapper wrapper) {
        byte[] body = wrapper.getContentAsByteArray();
        if (body == null || body.length == 0) {
            return "";
        }
        return new String(body, StandardCharsets.UTF_8);
    }

    private static String truncateBody(String body) {
        if (body == null) {
            return null;
        }
        return body.length() <= MAX_RESPONSE_BODY ? body : body.substring(0, MAX_RESPONSE_BODY);
    }

    private static String sha256Hex(String raw) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(raw.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                sb.append(Character.forDigit((b >> 4) & 0xF, 16));
                sb.append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }

    private static String firstNonBlank(String... values) {
        if (values == null) {
            return null;
        }
        for (String v : values) {
            if (v != null && !v.isBlank()) {
                return v.trim();
            }
        }
        return null;
    }

    /** Redis / DB 共用的幂等记录条目（JSON 序列化） */
    @Data
    public static class RecordEntry {

        public static final String STATUS_PROCESSING = "processing";
        public static final String STATUS_DONE = "done";

        /** processing=处理中；done=已完成可回放 */
        private String status;
        private String bodyHash;
        private String method;
        private String path;
        private Integer responseCode;
        private String responseBody;

        boolean isProcessing() {
            return STATUS_PROCESSING.equals(status);
        }

        static RecordEntry done(String bodyHash, String method, String path, int responseCode, String responseBody) {
            RecordEntry entry = new RecordEntry();
            entry.status = STATUS_DONE;
            entry.bodyHash = bodyHash;
            entry.method = method;
            entry.path = path;
            entry.responseCode = responseCode;
            entry.responseBody = truncateBody(responseBody);
            return entry;
        }

        static RecordEntry restore(String bodyHash, String method, String path, Integer responseCode, String responseBody) {
            RecordEntry entry = new RecordEntry();
            entry.status = STATUS_DONE;
            entry.bodyHash = bodyHash;
            entry.method = method;
            entry.path = path;
            entry.responseCode = responseCode;
            entry.responseBody = responseBody;
            return entry;
        }
    }
}
