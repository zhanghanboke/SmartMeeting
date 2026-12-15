package com.wbu.smartmeeting.ui;

import com.wbu.smartmeeting.media.client.MediaException;
import com.wbu.smartmeeting.model.User;
import com.wbu.smartmeeting.model.enums.MeetingStatus;
import com.wbu.smartmeeting.util.AppLogger;
import com.wbu.smartmeeting.util.BusinessException;
import com.wbu.smartmeeting.util.FileUtil;
import com.wbu.smartmeeting.util.FxUtil;
import com.wbu.smartmeeting.util.Validator;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * 界面公共工具：样式表加载、控件工厂、后台任务（不卡 UI 线程）、弹窗、徽标、表格列、剪贴板。
 *
 * <p>约定：所有耗时调用（DB / 媒体信令）走 {@link #runAsync}（守护线程），回调一定切回 JavaFX 应用线程；
 * 业务异常用 {@code BusinessException.getMessage()} 原文展示，其他异常统一「系统异常：…」。</p>
 */
public final class UiCommon {

    private static final Logger LOG = AppLogger.getLogger(UiCommon.class);

    /** 样式表 classpath 路径。 */
    public static final String CSS = "/ui/smartmeeting.css";

    private UiCommon() {
    }

    // ------------------------------------------------------------ 样式表

    /** 给场景挂上统一 CSS（重复调用安全）。 */
    public static void applyStyles(Scene scene) {
        if (scene == null) {
            return;
        }
        try {
            var url = UiCommon.class.getResource(CSS);
            if (url == null) {
                LOG.warning("未找到样式表 " + CSS + "，界面将使用默认样式");
                return;
            }
            String href = url.toExternalForm();
            if (!scene.getStylesheets().contains(href)) {
                scene.getStylesheets().add(href);
            }
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "加载样式表失败：" + e.getMessage(), e);
        }
    }

    // ------------------------------------------------------------ 文本 / 常用控件

    public static Label label(String text, String... styleClasses) {
        Label l = new Label(text == null ? "" : text);
        l.getStyleClass().addAll(styleClasses);
        return l;
    }

    public static Label wrapLabel(String text, String... styleClasses) {
        Label l = label(text, styleClasses);
        l.setWrapText(true);
        return l;
    }

    public static Label h1(String text) {
        return label(text, "text-h1");
    }

    public static Label h2(String text) {
        return label(text, "text-h2");
    }

    public static Label h3(String text) {
        return label(text, "text-h3");
    }

    public static Label sub(String text) {
        return label(text, "text-sub");
    }

    public static Label hint(String text) {
        Label l = wrapLabel(text, "text-hint");
        return l;
    }

    public static Label fieldLabel(String text) {
        return label(text, "text-label");
    }

    public static Label errorLabel() {
        Label l = wrapLabel("", "text-error");
        l.setManaged(false);
        l.setVisible(false);
        return l;
    }

    /** 设置错误提示文本（空文本则隐藏并让出布局空间）。 */
    public static void setError(Label errorLabel, String message) {
        if (errorLabel == null) {
            return;
        }
        boolean show = message != null && !message.isBlank();
        errorLabel.setText(show ? message : "");
        errorLabel.setVisible(show);
        errorLabel.setManaged(show);
    }

    public static TextField textField(String prompt) {
        TextField f = new TextField();
        f.setPromptText(prompt);
        return f;
    }

    /** 只读展示框（灰底、不可编辑）。 */
    public static TextField readonlyField(String text) {
        TextField f = new TextField(text == null ? "" : text);
        f.setEditable(false);
        f.setFocusTraversable(false);
        f.getStyleClass().add("readonly-field");
        f.setMaxWidth(Double.MAX_VALUE);
        return f;
    }

    /** 按钮工厂（样式类：btn-primary / btn-secondary / btn-danger / btn-ghost / btn-link）。 */
    public static Button button(String text, String... styleClasses) {
        Button b = new Button(text);
        b.getStyleClass().addAll(styleClasses);
        return b;
    }

    public static Button primaryButton(String text) {
        return button(text, "btn-primary");
    }

    public static Button secondaryButton(String text) {
        return button(text, "btn-secondary");
    }

    public static Button dangerButton(String text) {
        return button(text, "btn-danger");
    }

    public static Button ghostButton(String text) {
        return button(text, "btn-ghost");
    }

    public static Button linkButton(String text) {
        return button(text, "btn-link");
    }

    /** 横向弹簧（撑开空白）。 */
    public static Region hSpacer() {
        Region r = new Region();
        HBox.setHgrow(r, Priority.ALWAYS);
        return r;
    }

    /** 纵向弹簧。 */
    public static Region vSpacer() {
        Region r = new Region();
        VBox.setVgrow(r, Priority.ALWAYS);
        return r;
    }

    /** 白色圆角卡片容器（带轻阴影）。 */
    public static VBox card(Node... children) {
        VBox box = new VBox(12);
        box.getStyleClass().add("card");
        box.getChildren().addAll(children);
        return box;
    }

    public static VBox cardFlat(Node... children) {
        VBox box = new VBox(8);
        box.getStyleClass().add("card-flat");
        box.getChildren().addAll(children);
        return box;
    }

    /** 键值对一行（左：灰字键，右：粗体值）。 */
    public static HBox kvRow(String key, String value) {
        Label k = label(key, "kv-key");
        k.setMinWidth(86);
        Label v = wrapLabel(value == null ? "（无）" : value, "kv-val");
        HBox row = new HBox(8, k, v);
        row.setAlignment(Pos.TOP_LEFT);
        HBox.setHgrow(v, Priority.ALWAYS);
        v.setMaxWidth(Double.MAX_VALUE);
        return row;
    }

    // ------------------------------------------------------------ 徽标 / 头像

    public static Label badge(String text, String variant) {
        Label l = label(text, "badge");
        l.getStyleClass().add("badge-" + (variant == null ? "gray" : variant));
        return l;
    }

    /** 会议状态 → 徽标配色（待开始 amber / 进行中 green / 已结束 gray）。 */
    public static String statusVariant(MeetingStatus status) {
        if (status == null) {
            return "gray";
        }
        return switch (status) {
            case SCHEDULED -> "amber";
            case ONGOING -> "green";
            case ENDED -> "gray";
        };
    }

    /** 会议状态中文（由枚举 label 兜底）。 */
    public static String statusLabel(MeetingStatus status) {
        return status == null ? "—" : status.getLabel();
    }

    /** 会议状态徽标：待开始（琥珀）/ 进行中（绿）/ 已结束（灰）。 */
    public static Label meetingStatusBadge(MeetingStatus status) {
        if (status == null) {
            return badge("—", "gray");
        }
        return badge(status.getLabel(), statusVariant(status));
    }

    /** 圆形头像：取会员名称首字符。 */
    public static StackPane avatar(String name, double size, boolean soft) {
        String ch = (name == null || name.isBlank()) ? "?" : name.trim().substring(0, 1).toUpperCase();
        Label l = label(ch, soft ? "avatar-soft" : "avatar");
        l.setStyle("-fx-font-size: " + Math.round(size * 0.42) + "px;");
        StackPane pane = new StackPane(l);
        pane.setMinSize(size, size);
        pane.setPrefSize(size, size);
        pane.setMaxSize(size, size);
        return pane;
    }

    // ------------------------------------------------------------ 后台任务

    /** 后台执行（守护线程），成功后切回 JavaFX 线程；失败统一弹错。 */
    public static <T> void runAsync(String actionName, Callable<T> work, Consumer<T> onSuccess) {
        runAsync(actionName, work, onSuccess, null);
    }

    /**
     * 后台执行；{@code onError} 为空时统一走 {@link #showError(Throwable)}（切回 JavaFX 线程弹窗）。
     */
    public static <T> void runAsync(String actionName, Callable<T> work, Consumer<T> onSuccess,
                                    Consumer<Throwable> onError) {
        Thread t = new Thread(() -> {
            try {
                T result = work.call();
                if (onSuccess != null) {
                    FxUtil.runLater(() -> onSuccess.accept(result));
                }
            } catch (Throwable e) {
                LOG.log(Level.WARNING, actionName + "失败：" + errorText(e), e);
                FxUtil.runLater(() -> {
                    if (onError != null) {
                        onError.accept(e);
                    } else {
                        showError(e);
                    }
                });
            }
        }, "ui-" + actionName);
        t.setDaemon(true);
        t.start();
    }

    /** 异常 → 可直接展示的中文文案（业务/媒体异常用原文，其余加「系统异常：」前缀）。 */
    public static String errorText(Throwable t) {
        if (t == null) {
            return "未知错误";
        }
        if (t instanceof BusinessException || t instanceof MediaException) {
            String m = t.getMessage();
            return (m == null || m.isBlank()) ? "操作失败" : m;
        }
        String m = t.getMessage();
        return "系统异常：" + ((m == null || m.isBlank()) ? t.getClass().getSimpleName() : m);
    }

    /** 统一错误提示（JavaFX 线程调用）。 */
    public static void showError(Throwable t) {
        if (t instanceof BusinessException || t instanceof MediaException) {
            FxUtil.errorAlert(errorText(t));
        } else {
            LOG.log(Level.WARNING, "界面操作异常：" + errorText(t), t);
            FxUtil.errorAlert(errorText(t));
        }
    }

    // ------------------------------------------------------------ 弹窗

    /**
     * 模态弹窗：{@code buttonSpecs} 形如 {@code "确认支付|btn-primary"}、{@code "取消|btn-secondary"}。
     *
     * @return 被点击按钮的文本；点关闭按钮/ESC 返回 null
     */
    public static String showModalDialog(Window owner, String title, Node content, double width, String... buttonSpecs) {
        Stage stage = new Stage();
        Brand.applyIcon(stage);
        if (owner != null) {
            stage.initOwner(owner);
        }
        stage.initModality(Modality.WINDOW_MODAL);
        stage.setTitle(title);
        stage.setResizable(false);

        final String[] result = {null};
        HBox bar = new HBox(10);
        bar.setAlignment(Pos.CENTER_RIGHT);
        String def = (buttonSpecs != null && buttonSpecs.length > 0) ? buttonSpecs[0] : "确定|btn-primary";
        boolean first = true;
        for (String spec : buttonSpecs == null ? new String[0] : buttonSpecs) {
            String[] parts = spec.split("\\|", 2);
            String text = parts[0];
            String style = parts.length > 1 ? parts[1] : "btn-secondary";
            Button b = button(text, style);
            b.setMinWidth(96);
            if (first) {
                b.setDefaultButton(true);
                first = false;
            } else {
                b.setCancelButton(true);
            }
            b.setOnAction(e -> {
                result[0] = text;
                stage.close();
            });
            bar.getChildren().add(b);
        }
        if (bar.getChildren().isEmpty()) {
            Button ok = primaryButton("确定");
            ok.setDefaultButton(true);
            ok.setMinWidth(96);
            ok.setOnAction(e -> stage.close());
            bar.getChildren().add(ok);
        }

        VBox root = new VBox(18, content, bar);
        root.getStyleClass().add("modal-root");
        root.setPadding(new Insets(24, 26, 20, 26));
        root.setFillWidth(true);
        Scene scene = new Scene(root, width, Region.USE_COMPUTED_SIZE);
        applyStyles(scene);
        stage.setScene(scene);
        if (owner != null) {
            stage.setOnShown(e -> {
                try {
                    stage.setX(Math.max(0, owner.getX() + (owner.getWidth() - stage.getWidth()) / 2));
                    stage.setY(Math.max(0, owner.getY() + (owner.getHeight() - stage.getHeight()) / 2));
                } catch (RuntimeException ignored) {
                    // 居中失败不影响展示
                }
            });
        }
        stage.showAndWait();
        return result[0];
    }

    /** 取当前节点的窗口（用于弹窗 owner）。 */
    public static Window windowOf(Node node) {
        if (node == null || node.getScene() == null) {
            return null;
        }
        return node.getScene().getWindow();
    }

    // ------------------------------------------------------------ 剪贴板 / 文件位置

    /** 复制文本到系统剪贴板。 */
    public static boolean copyText(String text) {
        try {
            ClipboardContent content = new ClipboardContent();
            content.putString(text == null ? "" : text);
            return Clipboard.getSystemClipboard().setContent(content);
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "复制到剪贴板失败：" + e.getMessage(), e);
            return false;
        }
    }

    /** 用系统资源管理器定位到 {@code storage.root} 下的相对路径文件。 */
    public static void openFileLocation(String relativePath) {
        try {
            if (relativePath == null || relativePath.isBlank()) {
                FxUtil.infoAlert("提示", "该会议暂无文件记录");
                return;
            }
            Path abs = FileUtil.resolveSafe(relativePath);
            if (!Files.exists(abs)) {
                FxUtil.infoAlert("文件不存在", "未找到文件：" + relativePath);
                return;
            }
            String os = System.getProperty("os.name", "").toLowerCase();
            if (os.contains("win")) {
                new ProcessBuilder("explorer.exe", "/select," + abs).start();
                return;
            }
            Path dir = abs.getParent();
            if (java.awt.Desktop.isDesktopSupported()
                    && java.awt.Desktop.getDesktop().isSupported(java.awt.Desktop.Action.OPEN)) {
                java.awt.Desktop.getDesktop().open(dir.toFile());
                return;
            }
            FxUtil.infoAlert("提示", "请手动打开目录：" + dir);
        } catch (Exception e) {
            LOG.log(Level.WARNING, "打开文件所在目录失败：" + e.getMessage(), e);
            FxUtil.errorAlert("无法打开文件所在目录：" + errorText(e));
        }
    }

    // ------------------------------------------------------------ 表格辅助

    /** 构造一列只读文本列。 */
    public static <S> TableColumn<S, String> textColumn(String title, double width, Function<S, String> extractor) {
        TableColumn<S, String> col = new TableColumn<>(title);
        col.setCellValueFactory(cd -> {
            String v = extractor.apply(cd.getValue());
            return new ReadOnlyStringWrapper(v == null ? "" : v);
        });
        col.setPrefWidth(width);
        col.setMinWidth(Math.min(width, 60));
        col.setSortable(false);
        col.setReorderable(false);
        return col;
    }

    /** 表格空态占位。 */
    public static void setPlaceholder(TableView<?> table, String message) {
        Label l = wrapLabel(message, "text-sub");
        l.setMaxWidth(460);
        l.setAlignment(Pos.CENTER);
        StackPane pane = new StackPane(l);
        pane.setPadding(new Insets(24));
        table.setPlaceholder(pane);
    }

    // ------------------------------------------------------------ 文案 / 格式化

    public static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public static String formatTime(LocalDateTime time) {
        return time == null ? "—" : TIME_FMT.format(time);
    }

    /** 秒 → HH:mm:ss。 */
    public static String formatDuration(long totalSeconds) {
        long s = Math.max(0, totalSeconds);
        return String.format("%02d:%02d:%02d", s / 3600, (s % 3600) / 60, s % 60);
    }

    /** 字节 → 可读大小（B / KB / MB）。 */
    public static String formatSize(long bytes) {
        if (bytes <= 0) {
            return "0 B";
        }
        if (bytes < 1024) {
            return bytes + " B";
        }
        double kb = bytes / 1024.0;
        if (kb < 1024) {
            return String.format("%.1f KB", kb);
        }
        return String.format("%.1f MB", kb / 1024.0);
    }

    /** 毫秒 → 秒（一位小数，如「12.3 秒」）。 */
    public static String formatMillisAsSeconds(Integer ms) {
        if (ms == null || ms <= 0) {
            return "—";
        }
        double sec = ms / 1000.0;
        if (sec >= 60) {
            return String.format("%d 分 %.0f 秒", (int) (sec / 60), sec % 60);
        }
        return String.format("%.1f 秒", sec);
    }

    /** 会员身份标签：有效会员「会员 · 剩 N 天」；否则「普通用户」。 */
    public static String memberTag(User user) {
        if (user == null) {
            return "未登录";
        }
        if (user.getUserType() == com.wbu.smartmeeting.model.enums.UserType.VIP && user.getMemberEndTime() != null
                && user.getMemberEndTime().isAfter(LocalDateTime.now())) {
            return "会员 · " + daysLeftText(user.getMemberEndTime());
        }
        return "普通用户";
    }

    /** 剩余天数文本（按自然日差，最少「今日到期」）。 */
    public static String daysLeftText(LocalDateTime endTime) {
        if (endTime == null) {
            return "—";
        }
        long hours = Duration.between(LocalDateTime.now(), endTime).toHours();
        if (hours <= 0) {
            return "已到期";
        }
        long days = hours / 24;
        if (days <= 0) {
            return "不足 1 天";
        }
        return "剩 " + days + " 天";
    }

    /** 关键字命中摘要片段：围绕首个命中词前后各 20 字（未命中取正文前 40 字）。 */
    public static String snippet(String content, String keyword, int radius) {
        if (content == null || content.isBlank()) {
            return "（无正文）";
        }
        String flat = content.replaceAll("\\s+", " ").trim();
        int r = Math.max(5, radius);
        String kw = keyword == null ? "" : keyword.trim();
        String lower = flat.toLowerCase();
        int hit = -1;
        int hitLen = 0;
        if (!kw.isEmpty()) {
            for (String word : kw.split("\\s+")) {
                if (word.isEmpty()) {
                    continue;
                }
                int idx = lower.indexOf(word.toLowerCase());
                if (idx >= 0 && (hit < 0 || idx < hit)) {
                    hit = idx;
                    hitLen = word.length();
                }
            }
        }
        if (hit < 0) {
            return flat.length() <= r * 2 ? flat : flat.substring(0, r * 2) + "…";
        }
        int start = Math.max(0, hit - r);
        int end = Math.min(flat.length(), hit + hitLen + r);
        String piece = flat.substring(start, end);
        return (start > 0 ? "…" : "") + piece + (end < flat.length() ? "…" : "");
    }

    /** 校验非空文本（null 安全）。 */
    public static String trim(String s) {
        return Validator.trim(s);
    }
}
