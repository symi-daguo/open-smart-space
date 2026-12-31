/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.typehandler;

import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;

import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;

/**
 * PostgreSQL pgvector 的 vector 列 ←→ Java float[] 的写入映射（只写不读）
 *
 * 解决什么问题：
 *   kb_chunk.embedding 是 vector(1024)，Java 侧用 float[] 表示。
 *   MyBatis 没有任何内置 handler 认识 vector 类型，直接 setArray/setString 都会失败：
 *     setString → "column "embedding" is of type vector but expression is of type
 *                  character varying"（pgvector 只提供 vector→text 的输出转换，
 *                  没有 text→vector 的输入转换，PG 又不会隐式转换）
 *
 * 为什么必须用 ps.setObject(..., Types.OTHER)：
 *   Types.OTHER 让 PgJDBC 把参数标成 "unknown / unspecified"，
 *   由服务端按目标列（或 CAST 目标）推断类型，服务端拿到 '[1,2,3]' 字面量后
 *   按 vector 的输入函数解析 —— 这是 pgvector 官方推荐的 JDBC 写法。
 *   换成 setString 就是上面那个 cannot cast 的错；
 *   换成 PGobject(type="vector") 也能work，但要多引一个 org.postgresql.util 依赖到业务代码里，
 *   且 PGobject 的 type 名在 pgvector 里没有注册进驱动，跨驱动版本更脆。
 *
 * 为什么不用 com.pgvector 官方库（pgvector-java）：
 *   0.1.6 的用法是「拿到 Connection 后 registerTypes + registerVectorTypes」，
 *   Hikari 连接池下每条物理连接都要注册一次，得定制 DataSource / 拦 Connection 创建；
 *   而本方案**只写不读**（向量只在库内参与 <=> 计算，从不回到 JVM），
 *   引入这条链路换不来任何收益，还多一个需要跟着 pgvector 服务端版本升级的依赖。
 *   等真需要「读回向量在 Java 里算距离」时再换成官方库，届时这个 handler 直接删掉即可。
 *
 * 为什么三个 getNullableResult 直接返回 null：
 *   全方案没有任何路径需要把向量读进 JVM。返回 null 而不是抛异常，
 *   是为了让「顺手 select * 出来的 KB 分块」不至于炸掉（比如排障时用 MP 的 selectById）。
 *   代价是：拿到手的 KbChunkDO.embedding 永远是 null，不要拿它判断「有没有向量化」，
 *   要看 kb_document.status / chunk_count。
 *
 * 为什么没有 @MappedTypes(float[].class)：
 *   注解会让 MyBatis 全局接管所有 float[] 参数/结果，包括未来某个无关模块的
 *   普通数组字段（会被当成 vector 拼成 '[..]' 发出去）。这里只在
 *   KbChunkDO.embedding 与 KbChunkMapper 的 SQL 里显式引用，作用域更可控。
 */
public class PgVectorTypeHandler extends BaseTypeHandler<float[]> {

    @Override
    public void setNonNullParameter(PreparedStatement ps, int i, float[] v, JdbcType jdbcType)
            throws SQLException {
        // 手工拼 '[0.1,0.2,...]'：pgvector 的文本格式就是数组字面量。
        // 不用 Arrays.toString（会带空格，虽然能解析但多传 2 倍字节，10 万条向量下差几百 MB 出网流量）。
        StringBuilder sb = new StringBuilder(v.length * 10).append('[');
        for (int k = 0; k < v.length; k++) {
            if (k > 0) {
                sb.append(',');
            }
            sb.append(v[k]);
        }
        sb.append(']');
        ps.setObject(i, sb.toString(), Types.OTHER);
    }

    @Override
    public float[] getNullableResult(ResultSet rs, String columnName) throws SQLException {
        return null;
    }

    @Override
    public float[] getNullableResult(ResultSet rs, int columnIndex) throws SQLException {
        return null;
    }

    @Override
    public float[] getNullableResult(CallableStatement cs, int columnIndex) throws SQLException {
        return null;
    }
}
