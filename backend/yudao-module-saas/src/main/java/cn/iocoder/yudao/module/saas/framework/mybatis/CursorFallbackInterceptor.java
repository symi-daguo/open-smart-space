/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.framework.mybatis;

import lombok.extern.slf4j.Slf4j;
import org.apache.ibatis.cache.CacheKey;
import org.apache.ibatis.cursor.Cursor;
import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.plugin.*;
import org.apache.ibatis.session.ResultHandler;
import org.apache.ibatis.session.RowBounds;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Properties;

/**
 * 把 queryCursor 降级为普通 query 的拦截器
 *
 * 解决什么问题：
 *   MyBatis-Plus 3.5.17 的 BaseMapper.selectOne(wrapper) 会新开一个 SqlSession
 *   （SqlSessionFactory.openSession() 默认 autoCommit=false），
 *   再调用 selectCursor 查 "selectWithCursor" 语句。
 *   PostgreSQL 驱动在 fetchSize>0 且非自动提交时走服务端游标，
 *   session 关闭后 statement 随之关闭，任何后续访问都抛
 *   "org.postgresql.util.PSQLException: 这个 statement 已经被关闭"。
 *   表现为登录、按条码查产品等 selectOne 场景随机 500。
 *
 * 解法：
 *   在 Executor 层拦截 queryCursor，改用 query 把结果一次性读进内存，
 *   再用 ListCursor 包一层返回。调用方拿到的 Cursor 不再持有 JDBC 资源，
 *   session 关闭不影响遍历，从根上消除这个竞态。
 *
 * 代价：
 *   单次查询结果全量进内存。selectOne 语义下只取一行，实际无影响；
 *   真正的大结果集遍历（框架里没有）才会受影响。
 */
@Slf4j
@Component
@Intercepts({
        @Signature(type = Executor.class, method = "queryCursor",
                args = {MappedStatement.class, Object.class, RowBounds.class})
})
public class CursorFallbackInterceptor implements Interceptor {

    @Override
    @SuppressWarnings({"unchecked", "rawtypes"})
    public Object intercept(Invocation invocation) throws Throwable {
        Object[] args = invocation.getArgs();
        MappedStatement ms = (MappedStatement) args[0];
        Object parameter = args[1];
        RowBounds rowBounds = (RowBounds) args[2];
        Executor executor = (Executor) invocation.getTarget();

        // 直接走普通查询，结果落内存
        List<?> list = executor.query(ms, parameter, rowBounds, null);
        return new ListCursor(list);
    }

    @Override
    public Object plugin(Object target) {
        return Plugin.wrap(target, this);
    }

    @Override
    public void setProperties(Properties properties) {
        // 无需配置
    }
}
