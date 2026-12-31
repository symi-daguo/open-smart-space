/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.framework.mybatis;

import org.apache.ibatis.cursor.Cursor;

import java.io.IOException;
import java.util.Iterator;
import java.util.List;

/**
 * 基于内存 List 的 Cursor 实现
 *
 * 用途：给 {@link CursorFallbackInterceptor} 做返回值。
 * 它不持有 JDBC statement，所以 SqlSession 关闭后依然可以安全遍历——
 * 这正是绕开「statement 已经被关闭」的关键。
 */
public class ListCursor<T> implements Cursor<T> {

    private final List<T> list;
    private Iterator<T> iterator;
    private int index = 0;

    public ListCursor(List<T> list) {
        this.list = list;
        this.iterator = list.iterator();
    }

    @Override
    public boolean isOpen() {
        // 内存游标没有连接资源，永远视为已关闭（调用方不会再去 close 底层 statement）
        return false;
    }

    @Override
    public boolean isConsumed() {
        return !iterator.hasNext();
    }

    @Override
    public int getCurrentIndex() {
        return index;
    }

    @Override
    public Iterator<T> iterator() {
        // 允许重复取迭代器（MyBatis-Plus 的 selectOne 只取一次）
        if (!iterator.hasNext() && index == 0) {
            iterator = list.iterator();
        }
        return new Iterator<T>() {
            @Override
            public boolean hasNext() {
                return iterator.hasNext();
            }

            @Override
            public T next() {
                T t = iterator.next();
                index++;
                return t;
            }
        };
    }

    @Override
    public void close() throws IOException {
        // 无资源可释放
    }
}
