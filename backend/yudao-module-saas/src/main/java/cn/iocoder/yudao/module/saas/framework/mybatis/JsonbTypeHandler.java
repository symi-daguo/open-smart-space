/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.framework.mybatis;

import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;
import org.apache.ibatis.type.MappedJdbcTypes;
import org.apache.ibatis.type.MappedTypes;
import org.postgresql.util.PGobject;

import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * PostgreSQL jsonb 列的 String 映射
 *
 * 解决什么问题：
 *   brand_config.color_config 是 jsonb 类型，Java 侧想当普通 JSON 字符串处理。
 *   如果不做处理，MyBatis 用 setString 写入会报：
 *     column "color_config" is of type jsonb but expression is of type character varying
 *   （跟开关字段 Boolean → smallint 是同一类问题：PG 是强类型，不隐式转换）
 *
 * 做法：
 *   写入时用 PGobject 明确标注类型为 jsonb；读取时 PG 驱动把 jsonb 当字符串返回，
 *   直接用 getString 即可。
 *
 * 为什么不把列改成 text：
 *   jsonb 会在写入时校验 JSON 合法性 —— 脏数据进不了库，比应用层校验更可靠。
 *   项目里为了省事把 jsonb 改 text，后面就会出现「字段里存了半截 JSON」的问题。
 */
@MappedTypes(String.class)
@MappedJdbcTypes(value = {JdbcType.OTHER, JdbcType.VARCHAR}, includeNullJdbcType = true)
public class JsonbTypeHandler extends BaseTypeHandler<String> {

    @Override
    public void setNonNullParameter(PreparedStatement ps, int i, String parameter, JdbcType jdbcType)
            throws SQLException {
        PGobject obj = new PGobject();
        obj.setType("jsonb");
        obj.setValue(parameter);
        ps.setObject(i, obj);
    }

    @Override
    public String getNullableResult(ResultSet rs, String columnName) throws SQLException {
        return rs.getString(columnName);
    }

    @Override
    public String getNullableResult(ResultSet rs, int columnIndex) throws SQLException {
        return rs.getString(columnIndex);
    }

    @Override
    public String getNullableResult(CallableStatement cs, int columnIndex) throws SQLException {
        return cs.getString(columnIndex);
    }
}
