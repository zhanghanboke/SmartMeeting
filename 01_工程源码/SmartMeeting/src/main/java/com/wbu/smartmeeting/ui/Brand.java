package com.wbu.smartmeeting.ui;

import javafx.scene.control.Alert;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.stage.Stage;

/**
 * 应用品牌与校徽资源（武汉商学院 · 武商院智会 WBU Meet）。
 *
 * <p>校徽取自任务书封面校徽（透明底 {@code /ui/wbu_logo.png}，512×512）：
 * 用作窗口/任务栏图标、登录页品牌徽章、主界面侧栏 Logo 与提示弹窗图标。
 * 工程 artifactId 仍为 {@code SmartMeeting}（与文档/运行脚本/类路径一致）。</p>
 */
public final class Brand {

    /** 应用中文名（现代化品牌名）。 */
    public static final String NAME_ZH = "武商院智会";
    /** 应用英文名。 */
    public static final String NAME_EN = "WBU Meet";
    /** 品牌副标题。 */
    public static final String TAGLINE = "WBU Meet · 智能会议系统";
    /** 主窗口标题。 */
    public static final String TITLE = NAME_ZH + " · 智能会议系统";

    private static final String LOGO_RES = "/ui/wbu_logo.png";
    private static final String CSS_RES = "/ui/smartmeeting.css";
    private static Image cachedLogo;
    private static String cachedCss;

    private Brand() {
    }

    /** 校徽位图（懒加载缓存）。 */
    public static synchronized Image logoImage() {
        if (cachedLogo == null) {
            var url = Brand.class.getResource(LOGO_RES);
            if (url != null) {
                cachedLogo = new Image(url.toExternalForm(), false);
            }
        }
        return cachedLogo;
    }

    /** 校徽 ImageView（等比缩放）。 */
    public static ImageView logo(double size) {
        ImageView iv = new ImageView(logoImage());
        iv.setFitWidth(size);
        iv.setFitHeight(size);
        iv.setPreserveRatio(true);
        iv.setSmooth(true);
        return iv;
    }

    /** 给任意窗口设置任务栏/标题栏图标（校徽）。 */
    public static void applyIcon(Stage stage) {
        if (stage == null) {
            return;
        }
        Image img = logoImage();
        if (img != null && !stage.getIcons().contains(img)) {
            stage.getIcons().add(img);
        }
    }

    /** 样式表 URL（供 Alert 等独立场景加载同一主题）。 */
    public static synchronized String cssUrl() {
        if (cachedCss == null) {
            var url = Brand.class.getResource(CSS_RES);
            cachedCss = url == null ? "" : url.toExternalForm();
        }
        return cachedCss;
    }

    /** 给标准 Alert 弹窗统一校徽图标 + 主题样式。 */
    public static void applyAlert(Alert alert) {
        if (alert == null) {
            return;
        }
        Image img = logoImage();
        String css = cssUrl();
        alert.setOnShowing(e -> {
            try {
                if (!css.isBlank()) {
                    alert.getDialogPane().getStylesheets().add(css);
                }
                if (img != null && alert.getDialogPane().getScene() != null
                        && alert.getDialogPane().getScene().getWindow() instanceof Stage st) {
                    if (!st.getIcons().contains(img)) {
                        st.getIcons().add(img);
                    }
                }
            } catch (Throwable ignored) {
                // 图标/样式失败不影响弹窗展示
            }
        });
    }
}
