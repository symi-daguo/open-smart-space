/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal;

import cn.iocoder.yudao.module.saas.dal.mysql.search.ProjectTaskSearchMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stats.WorkbenchCalendarMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stats.WorkbenchMapper;
import org.apache.ibatis.annotations.Select;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.xml.sax.InputSource;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.StringReader;
import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * MyBatis {@code @Select("<script>...")} 脚本 XML 合法性回归。
 *
 * <p>注解脚本在应用启动时由 MyBatis 以 XML 解析：SQL 里的 {@code <}、{@code <>}
 * 必须写成 {@code &lt;} / {@code !=}，否则单测不会失败但服务启动会直接报
 * SAXParseException。本测试按 MyBatis 同样以空格拼接注解数组后逐个解析。</p>
 */
class MyBatisScriptXmlTest {

    @Test
    @DisplayName("工作台 / 日历 / 任务搜索动态 SQL 均为合法 XML 脚本，避免启动期 SAXParseException")
    void scriptAnnotations_areWellFormedXml() throws Exception {
        int checked = 0;
        for (Class<?> mapper : new Class<?>[]{WorkbenchMapper.class, WorkbenchCalendarMapper.class, ProjectTaskSearchMapper.class}) {
            for (Method method : mapper.getDeclaredMethods()) {
                Select select = method.getAnnotation(Select.class);
                if (select == null) {
                    continue;
                }
                String sql = String.join(" ", select.value());
                if (!sql.startsWith("<script>")) {
                    continue;
                }
                assertNotNull(parse(sql), mapper.getSimpleName() + "#" + method.getName());
                checked++;
            }
        }
        assertTrue(checked >= 20, "应覆盖工作台/日历/任务搜索的动态 SQL，实际=" + checked);
    }

    private static Document parse(String sql) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setExpandEntityReferences(false);
        return factory.newDocumentBuilder().parse(new InputSource(new StringReader(sql)));
    }
}
