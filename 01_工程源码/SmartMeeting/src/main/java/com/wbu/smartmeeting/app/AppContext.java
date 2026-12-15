package com.wbu.smartmeeting.app;

import com.wbu.smartmeeting.dao.MeetingDao;
import com.wbu.smartmeeting.dao.MeetingEventDao;
import com.wbu.smartmeeting.dao.MeetingMemberDao;
import com.wbu.smartmeeting.dao.MinutesDao;
import com.wbu.smartmeeting.dao.RechargeOrderDao;
import com.wbu.smartmeeting.dao.UserDao;
import com.wbu.smartmeeting.dao.impl.JdbcMeetingDao;
import com.wbu.smartmeeting.dao.impl.JdbcMeetingEventDao;
import com.wbu.smartmeeting.dao.impl.JdbcMeetingMemberDao;
import com.wbu.smartmeeting.dao.impl.JdbcMinutesDao;
import com.wbu.smartmeeting.dao.impl.JdbcRechargeOrderDao;
import com.wbu.smartmeeting.dao.impl.JdbcUserDao;
import com.wbu.smartmeeting.service.MeetingService;
import com.wbu.smartmeeting.service.MinutesService;
import com.wbu.smartmeeting.service.RechargeService;
import com.wbu.smartmeeting.service.UserService;
import com.wbu.smartmeeting.service.impl.MeetingServiceImpl;
import com.wbu.smartmeeting.service.impl.MinutesServiceImpl;
import com.wbu.smartmeeting.service.impl.RechargeServiceImpl;
import com.wbu.smartmeeting.service.impl.UserServiceImpl;
import com.wbu.smartmeeting.util.AppLogger;
import com.wbu.smartmeeting.util.Config;
import com.wbu.smartmeeting.util.DbUtil;
import com.wbu.smartmeeting.util.FileUtil;
import com.wbu.smartmeeting.whisper.WhisperProcessManager;

import java.util.logging.Logger;

/**
 * 应用装配体（单例，手工依赖注入 + 简易工厂）。
 *
 * <p>职责：建并持有全部 Dao / Service（构造器注入，依赖方向 {@code ui -> service -> dao -> util}，无循环）；
 * 界面层只通过 {@code AppContext.getInstance().getXxxService()} 取服务，<b>不直接 new Dao</b>。</p>
 *
 * <p>用法：
 * <pre>
 *   // SmartMeetingApp.init()
 *   boolean dbOk = AppContext.init();
 *   // 任意界面
 *   UserService userService = AppContext.getInstance().getUserService();
 * </pre>
 * </p>
 */
public final class AppContext {

    private static final Logger LOG = AppLogger.getLogger(AppContext.class);

    private static volatile AppContext instance;

    // ---- DAO ----
    private final UserDao userDao;
    private final RechargeOrderDao rechargeOrderDao;
    private final MeetingDao meetingDao;
    private final MeetingMemberDao meetingMemberDao;
    private final MinutesDao minutesDao;
    private final MeetingEventDao meetingEventDao;

    // ---- Service ----
    private final UserService userService;
    private final RechargeService rechargeService;
    private final MeetingService meetingService;
    private final MinutesService minutesService;

    private AppContext() {
        this.userDao = new JdbcUserDao();
        this.rechargeOrderDao = new JdbcRechargeOrderDao();
        this.meetingDao = new JdbcMeetingDao();
        this.meetingMemberDao = new JdbcMeetingMemberDao();
        this.minutesDao = new JdbcMinutesDao();
        this.meetingEventDao = new JdbcMeetingEventDao();

        this.userService = new UserServiceImpl(userDao);
        this.rechargeService = new RechargeServiceImpl(userDao, rechargeOrderDao);
        this.meetingService = new MeetingServiceImpl(meetingDao, meetingMemberDao, meetingEventDao, userDao, userService);
        this.minutesService = new MinutesServiceImpl(meetingDao, meetingMemberDao, minutesDao, meetingEventDao);
    }

    public static AppContext getInstance() {
        AppContext local = instance;
        if (local == null) {
            synchronized (AppContext.class) {
                local = instance;
                if (local == null) {
                    local = new AppContext();
                    instance = local;
                }
            }
        }
        return local;
    }

    /**
     * 启动装配（SmartMeetingApp.init() 里调一次即可）：
     * 建数据目录 -> 记启动日志 -> 探测数据库连通性。**不抛异常**。
     *
     * @return {@code true} 数据库可用；{@code false} 不可用（登录页底部状态显示「数据库：未连接」）
     */
    public static boolean init() {
        long start = System.currentTimeMillis();
        FileUtil.initDirs();
        getInstance();
        boolean dbOk = DbUtil.ping();
        LOG.info("AppContext 初始化完成：数据库" + (dbOk ? "已连接" : "未连接") + "，配置来源=" + Config.sources()
                + "，耗时=" + (System.currentTimeMillis() - start) + "ms");
        if (!dbOk) {
            LOG.warning("数据库不可用，请检查 config.local.properties 的 db.url/db.username/db.password，以及 MySQL 服务是否启动");
        }
        return dbOk;
    }

    /** 数据库连通性（登录页底部状态刷新用）。 */
    public boolean pingDatabase() {
        return DbUtil.ping();
    }

    /** 进程退出前的资源释放（停纪要后台线程池、销毁本地 Whisper 子进程）。幂等。 */
    public void shutdown() {
        LOG.info("AppContext 关闭：释放纪要线程池与 Whisper 子进程");
        try {
            minutesService.shutdown();
        } catch (Exception e) {
            LOG.warning("关闭纪要线程池失败：" + e.getMessage());
        }
        try {
            WhisperProcessManager.shutdown();
        } catch (Exception e) {
            LOG.warning("关闭 Whisper 子进程失败：" + e.getMessage());
        }
    }

    // ------------------------------------------------------------ getters

    public UserDao getUserDao() {
        return userDao;
    }

    public RechargeOrderDao getRechargeOrderDao() {
        return rechargeOrderDao;
    }

    public MeetingDao getMeetingDao() {
        return meetingDao;
    }

    public MeetingMemberDao getMeetingMemberDao() {
        return meetingMemberDao;
    }

    public MinutesDao getMinutesDao() {
        return minutesDao;
    }

    public MeetingEventDao getMeetingEventDao() {
        return meetingEventDao;
    }

    public UserService getUserService() {
        return userService;
    }

    public RechargeService getRechargeService() {
        return rechargeService;
    }

    public MeetingService getMeetingService() {
        return meetingService;
    }

    public MinutesService getMinutesService() {
        return minutesService;
    }
}
