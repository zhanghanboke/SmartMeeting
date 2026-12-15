package com.wbu.smartmeeting.util;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * 数据库连接工具（JDBC DriverManager，无连接池——单机桌面端、并发极低，够用且少依赖）。
 *
 * <p>约定：{@link #getConnection()} 失败一律抛 {@code BusinessException(DB_ERROR)}，SQL 细节只进日志。</p>
 */
public final class DbUtil {

    private static final Logger LOG = AppLogger.getLogger(DbUtil.class);

    static {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException e) {
            LOG.log(Level.WARNING, "未找到 com.mysql.cj.jdbc.Driver，请确认 mysql-connector-j 在 classpath 中", e);
        }
    }

    private DbUtil() {
    }

    /** 取一个新连接（调用方负责关闭，建议 try-with-resources）。 */
    public static Connection getConnection() {
        String url = Config.get("db.url");
        String user = Config.get("db.username");
        String password = Config.get("db.password", "");
        if (url == null || url.isBlank()) {
            throw new BusinessException(ErrorCode.DB_ERROR, "数据库连接地址未配置（db.url）");
        }
        try {
            return DriverManager.getConnection(url, user, password);
        } catch (SQLException e) {
            LOG.log(Level.SEVERE, "获取数据库连接失败：" + e.getMessage(), e);
            throw new BusinessException(ErrorCode.DB_ERROR, ErrorCode.DB_ERROR.getDefaultMessage(), e);
        }
    }

    /** 连通性探测（登录页底部状态 / 启动日志用），不抛异常。 */
    public static boolean ping() {
        try (Connection conn = getConnection()) {
            return conn.isValid(2);
        } catch (Exception e) {
            LOG.log(Level.WARNING, "数据库连通性探测失败：" + e.getMessage());
            return false;
        }
    }

    /** 安静关闭（null 安全）。 */
    public static void closeQuietly(AutoCloseable... resources) {
        if (resources == null) {
            return;
        }
        for (AutoCloseable r : resources) {
            if (r == null) {
                continue;
            }
            try {
                r.close();
            } catch (Exception ignored) {
                // 关闭失败无需处理
            }
        }
    }

    /** 判断 SQLException 是否为唯一键冲突（MySQL error code 1062 / SQLState 23000）。 */
    public static boolean isDuplicateKey(SQLException e) {
        if (e == null) {
            return false;
        }
        if (e.getErrorCode() == 1062) {
            return true;
        }
        String state = e.getSQLState();
        return "23000".equals(state) && e.getMessage() != null
                && (e.getMessage().contains("Duplicate") || e.getMessage().contains("duplicate"));
    }
}
