package com.wbu.smartmeeting.util;

import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * JavaFX 辅助工具：线程切换 + 弹窗 + 统一异常兜底。
 *
 * <p>关键约束（02_系统架构设计.md §9/§10）：**JavaFX 未初始化时调用任何方法都不抛异常**——
 * 单元测试、纯后端脚本、启动早期都能安全调用（此时弹窗退化为写日志）。</p>
 */
public final class FxUtil {

    private static final Logger LOG = AppLogger.getLogger(FxUtil.class);

    /** 可抛异常的任务（UI 事件最外层用 {@link #runSafely} 包一层）。 */
    @FunctionalInterface
    public interface ThrowingRunnable {
        void run() throws Exception;
    }

    private FxUtil() {
    }

    /** 当前进程 JavaFX 工具包是否已启动可用。 */
    public static boolean isFxAvailable() {
        try {
            if (javafx.application.Platform.isFxApplicationThread()) {
                return true;
            }
            javafx.application.Platform.runLater(() -> {
                // 探测用空任务
            });
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 是否已在 JavaFX 应用线程。 */
    public static boolean isFxThread() {
        try {
            return javafx.application.Platform.isFxApplicationThread();
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * 切到 JavaFX 应用线程执行；已在应用线程则直接执行；工具包未启动则当前线程直接执行（绝不抛异常）。
     */
    public static void runLater(Runnable task) {
        if (task == null) {
            return;
        }
        try {
            if (javafx.application.Platform.isFxApplicationThread()) {
                task.run();
                return;
            }
            javafx.application.Platform.runLater(task);
        } catch (Throwable t) {
            try {
                task.run();
            } catch (Throwable inner) {
                LOG.log(Level.WARNING, "任务在非 JavaFX 线程执行时失败：" + inner.getMessage(), inner);
            }
        }
    }

    /** 信息提示框（非 JavaFX 环境只写日志）。 */
    public static void infoAlert(String message) {
        infoAlert("提示", message);
    }

    public static void infoAlert(String title, String message) {
        if (!showAlert(javafx.scene.control.Alert.AlertType.INFORMATION, title, message)) {
            LOG.info("[提示] " + title + "：" + message);
        }
    }

    /** 错误提示框（非 JavaFX 环境只写日志）。 */
    public static void errorAlert(String message) {
        errorAlert("错误", message);
    }

    public static void errorAlert(String title, String message) {
        if (!showAlert(javafx.scene.control.Alert.AlertType.ERROR, title, message)) {
            LOG.warning("[错误] " + title + "：" + message);
        }
    }

    /** 确认框：确定返回 true。非 JavaFX 环境返回 false（并记日志），避免阻塞。 */
    public static boolean confirmAlert(String message) {
        return confirmAlert("请确认", message);
    }

    public static boolean confirmAlert(String title, String message) {
        try {
            if (!isFxAvailable()) {
                LOG.info("[确认] " + title + "：" + message + "（非 JavaFX 环境，按“取消”处理）");
                return false;
            }
            if (!javafx.application.Platform.isFxApplicationThread()) {
                runLater(() -> confirmAlert(title, message));
                return false;
            }
            javafx.scene.control.Alert alert = new javafx.scene.control.Alert(
                    javafx.scene.control.Alert.AlertType.CONFIRMATION, message,
                    javafx.scene.control.ButtonType.OK, javafx.scene.control.ButtonType.CANCEL);
            alert.setTitle(title);
            alert.setHeaderText(null);
            applyAlertIcon(alert);
            return alert.showAndWait().filter(b -> b == javafx.scene.control.ButtonType.OK).isPresent();
        } catch (Throwable t) {
            LOG.log(Level.WARNING, "确认框展示失败：" + t.getMessage(), t);
            return false;
        }
    }

    /** 给标准 Alert 设置校徽图标并加载统一主题（保持与主界面一致的视觉）。 */
    private static void applyAlertIcon(javafx.scene.control.Alert alert) {
        try {
            java.net.URL imgUrl = FxUtil.class.getResource("/ui/wbu_logo.png");
            java.net.URL cssUrl = FxUtil.class.getResource("/ui/smartmeeting.css");
            final javafx.scene.image.Image img = imgUrl == null ? null : new javafx.scene.image.Image(imgUrl.toExternalForm(), false);
            final String css = cssUrl == null ? "" : cssUrl.toExternalForm();
            alert.setOnShowing(e -> {
                try {
                    if (!css.isBlank()) {
                        alert.getDialogPane().getStylesheets().add(css);
                    }
                    if (img != null && alert.getDialogPane().getScene() != null
                            && alert.getDialogPane().getScene().getWindow() instanceof javafx.stage.Stage st) {
                        if (!st.getIcons().contains(img)) {
                            st.getIcons().add(img);
                        }
                    }
                } catch (Throwable ignored) {
                    // 视觉增强失败不影响弹窗
                }
            });
        } catch (Throwable ignored) {
            // 视觉增强失败不影响弹窗
        }
    }

    private static boolean showAlert(javafx.scene.control.Alert.AlertType type, String title, String message) {
        try {
            if (!isFxAvailable()) {
                return false;
            }
            if (!javafx.application.Platform.isFxApplicationThread()) {
                runLater(() -> showAlert(type, title, message));
                return true;
            }
            javafx.scene.control.Alert alert = new javafx.scene.control.Alert(type, message == null ? "" : message,
                    javafx.scene.control.ButtonType.OK);
            alert.setTitle(title);
            alert.setHeaderText(null);
            applyAlertIcon(alert);
            alert.showAndWait();
            return true;
        } catch (Throwable t) {
            LOG.log(Level.WARNING, "弹窗展示失败：" + t.getMessage(), t);
            return false;
        }
    }

    /**
     * 统一异常兜底（UI 事件最外层必用）：
     * BusinessException -> 直接展示中文提示；其他异常 -> 记日志并展示「系统异常：…」。
     */
    public static void runSafely(ThrowingRunnable task) {
        runSafely("操作", task);
    }

    public static void runSafely(String actionName, ThrowingRunnable task) {
        if (task == null) {
            return;
        }
        try {
            task.run();
        } catch (BusinessException e) {
            LOG.log(Level.WARNING, actionName + "失败（业务异常 " + e.getCode() + "）：" + e.getMessage());
            errorAlert(e.getMessage());
        } catch (Exception e) {
            LOG.log(Level.SEVERE, actionName + "失败（未预期异常）：" + e.getMessage(), e);
            String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            errorAlert("系统异常：" + msg);
        }
    }
}
