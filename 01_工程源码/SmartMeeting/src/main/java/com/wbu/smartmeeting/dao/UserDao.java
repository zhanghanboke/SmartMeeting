package com.wbu.smartmeeting.dao;

import com.wbu.smartmeeting.model.User;
import com.wbu.smartmeeting.model.enums.UserType;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;

/**
 * {@code t_user} 数据访问接口（实现：{@code dao.impl.JdbcUserDao}）。
 *
 * <p>约定：所有方法用 {@code PreparedStatement} 占位符；{@code SQLException} 一律包成
 * {@code BusinessException(DB_ERROR)}（细节只进日志），调用方永远不接 {@code SQLException}。
 * 带 {@code Connection} 参数的重载用于<b>事务内</b>调用：不新建、不关闭连接，异常原样抛 {@code SQLException}，由 Service 决定 commit/rollback。</p>
 */
public interface UserDao {

    /** 按主键查（不存在返回 null）。 */
    User findById(long userId);

    /** 按会员名称查（= 登录账号；不存在返回 null）。 */
    User findByMemberName(String memberName);

    /** 会员名称是否已被占用。 */
    boolean existsByMemberName(String memberName);

    /** 新增用户，返回自增主键并回填 {@code user.id}；会员名称唯一键冲突抛 {@code DUPLICATE_MEMBER_NAME}。 */
    long insert(User user);

    /** 写最后登录时间。 */
    void updateLoginTime(long userId, LocalDateTime time);

    /** 充值后更新用户类型与会员起止时间（userType=NORMAL 用于“到期降级回写”，此时时间保持原值）。 */
    void updateAfterRecharge(long userId, UserType userType, LocalDateTime memberStartTime, LocalDateTime memberEndTime);

    /** 只改联系方式。 */
    void updateContact(long userId, String contact);

    /**
     * 个人中心资料更新：单条 SQL 原子更新会员名称与联系方式（避免“先改名字成功、再改联系方式失败”的半更新）。
     * {@code member_name} 唯一键冲突抛 {@code DUPLICATE_MEMBER_NAME}。
     */
    void updateProfile(long userId, String memberName, String contact);

    /** 改会员名称（= 登录账号，须唯一；冲突抛 {@code DUPLICATE_MEMBER_NAME}）。 */
    void updateMemberName(long userId, String memberName);

    /** 改密码哈希与盐。 */
    void updatePassword(long userId, String passwordHash, String salt);

    /** 查全部用户（按 id 升序；测试/演示用）。 */
    List<User> listAll();

    // ------------------------------------------------------------ 事务版（不关连接，抛 SQLException）

    /** 事务内加行锁查询：{@code SELECT ... FOR UPDATE}（充值防并发双击）。 */
    User findByIdForUpdate(long userId, Connection conn) throws SQLException;

    /** 事务内更新会员状态（充值用）。 */
    void updateAfterRecharge(long userId, UserType userType, LocalDateTime memberStartTime, LocalDateTime memberEndTime,
                             Connection conn) throws SQLException;
}
