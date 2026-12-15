-- ============================================================
-- 局域网联机：为舍友/其他电脑创建低权限数据库账号（仅在主机 MySQL 执行一次）
-- 用法（主机）：mysql -uroot -p < 01_工程源码\SmartMeeting\sql\lan_guest_user.sql
-- 说明：只授予 smart_meeting_pro 库的 SELECT/INSERT/UPDATE/DELETE；密码可按需修改，
--       并与舍友客户端 config.local.properties 的 db.username / db.password 保持一致。
-- ============================================================
CREATE USER IF NOT EXISTS 'sm_guest'@'%' IDENTIFIED BY 'SmGuest#2026';
GRANT SELECT, INSERT, UPDATE, DELETE ON smart_meeting_pro.* TO 'sm_guest'@'%';
FLUSH PRIVILEGES;
SELECT user, host FROM mysql.user WHERE user = 'sm_guest';
