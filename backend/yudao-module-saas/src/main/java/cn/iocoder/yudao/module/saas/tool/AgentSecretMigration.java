/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.tool;

import cn.iocoder.yudao.module.saas.dal.typehandler.EncryptedStringTypeHandler;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * 存量 api_key 明文迁移 / 回滚工具。
 *
 * <p>用法（先备份，再执行；不需要启动 Spring）：
 * <pre>
 *   java -cp target/classes:postgresql.jar cn.iocoder.yudao.module.saas.tool.AgentSecretMigration \
 *        --url jdbc:postgresql://127.0.0.1:15432/saas --user saas --password ****
 *
 *   回滚（解密回明文）：
 *   ... AgentSecretMigration --rollback --url ... --user ... --password ...
 * </pre>
 *
 * <p>幂等：加密时跳过已带 {@code enc:v1:} 前缀的值；回滚时跳过没有前缀的值。
 * 密钥必须与运行中的应用一致（SAAS_SECRET_KEY / HA_TOKEN_KEY）。
 *
 * <p>建议先备份：
 * <pre>
 *   pg_dump -t agent_llm_config -t kb_embedding_config -t brand_kb_config ... > backup.sql
 * </pre>
 */
public final class AgentSecretMigration {

    private static final String[][] TARGETS = {
            {"agent_llm_config", "api_key"},
            {"kb_embedding_config", "api_key"},
            {"brand_kb_config", "api_key"},
    };

    private AgentSecretMigration() {
    }

    public static void main(String[] args) throws Exception {
        String url = arg(args, "--url", env("DB_URL"));
        String user = arg(args, "--user", env("DB_USERNAME"));
        String password = arg(args, "--password", env("DB_PASSWORD"));
        boolean rollback = has(args, "--rollback");
        if (url == null || user == null) {
            System.err.println("缺少数据库连接参数：--url / --user（或 DB_URL / DB_USERNAME）");
            System.exit(2);
        }

        int total = 0;
        try (Connection connection = DriverManager.getConnection(url, user, password == null ? "" : password)) {
            connection.setAutoCommit(false);
            try {
                for (String[] target : TARGETS) {
                    total += migrateTable(connection, target[0], target[1], rollback);
                }
                connection.commit();
            } catch (Exception e) {
                connection.rollback();
                throw e;
            }
        }
        System.out.printf("[%s] 完成，共更新 %d 行%n", rollback ? "回滚" : "加密", total);
    }

    private static int migrateTable(Connection connection, String table, String column, boolean rollback)
            throws SQLException {
        List<Object[]> updates = new ArrayList<>();
        String select = "SELECT id, " + column + " FROM " + table
                + " WHERE " + column + " IS NOT NULL AND " + column + " <> ''";
        try (PreparedStatement ps = connection.prepareStatement(select);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                long id = rs.getLong(1);
                String stored = rs.getString(2);
                String converted = rollback
                        ? decryptForRollback(stored)
                        : EncryptedStringTypeHandler.encrypt(stored);
                if (converted != null && !converted.equals(stored)) {
                    updates.add(new Object[]{id, converted});
                }
            }
        }
        if (updates.isEmpty()) {
            System.out.printf("[%s] 无需处理%n", table);
            return 0;
        }
        String update = "UPDATE " + table + " SET " + column + " = ? WHERE id = ?";
        try (PreparedStatement ps = connection.prepareStatement(update)) {
            for (Object[] row : updates) {
                ps.setString(1, (String) row[1]);
                ps.setLong(2, (Long) row[0]);
                ps.addBatch();
            }
            ps.executeBatch();
        }
        System.out.printf("[%s] 更新 %d 行%n", table, updates.size());
        return updates.size();
    }

    private static String decryptForRollback(String stored) {
        if (!stored.startsWith(EncryptedStringTypeHandler.PREFIX)) {
            return stored;
        }
        String plain = EncryptedStringTypeHandler.decrypt(stored);
        if (plain == null) {
            System.err.println("[回滚] 存在无法解密的密文，跳过该行（请确认密钥与加密时一致）");
            return null;
        }
        return plain;
    }

    private static String arg(String[] args, String name, String fallback) {
        for (int i = 0; i < args.length - 1; i++) {
            if (name.equals(args[i])) {
                return args[i + 1];
            }
        }
        return fallback;
    }

    private static boolean has(String[] args, String name) {
        for (String arg : args) {
            if (name.equals(arg)) {
                return true;
            }
        }
        return false;
    }

    private static String env(String name) {
        return System.getenv(name);
    }
}
