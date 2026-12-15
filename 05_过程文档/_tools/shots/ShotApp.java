import com.wbu.smartmeeting.app.AppContext;
import com.wbu.smartmeeting.app.MediaServerBootstrap;
import com.wbu.smartmeeting.model.dto.LoginResult;
import com.wbu.smartmeeting.ui.MainView;
import com.wbu.smartmeeting.ui.SessionContext;
import com.wbu.smartmeeting.ui.ViewNavigator;

import javafx.animation.PauseTransition;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TextInputControl;
import javafx.scene.image.WritableImage;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.Duration;

import javax.imageio.ImageIO;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

public class ShotApp extends Application {

    Stage main;
    Path outDir;
    final List<Object[]> sched = new ArrayList<>();
    static final String DONE_NO = "297706542"; // 已生成纪要的会议（TC-19 语音场）
    /** 每次运行使用新的注册演示账号（避免与历史运行重名；同时用于充值时演示「普通用户」） */
    final String regName = "wangfang" + (10 + (int) (Math.random() * 89));
    final String regPwd = "Wf123456";

    void at(long ms, Runnable r) {
        sched.add(new Object[]{ms, r});
    }

    @Override
    public void init() {
        AppContext.init();
        MediaServerBootstrap.tryStart();
        try { AppContext.getInstance().getMeetingService().recoverAbnormalMeetings(); } catch (Throwable ignored) {}
    }

    @Override
    public void start(Stage stage) {
        this.main = stage;
        String out = getParameters().getRaw().isEmpty() ? "shots" : getParameters().getRaw().get(0);
        outDir = Paths.get(out).toAbsolutePath();
        try { Files.createDirectories(outDir); } catch (Exception e) { e.printStackTrace(); }

        ViewNavigator.get().start(stage, true, MediaServerBootstrap.current());

        // ---------------- 时间线（绝对毫秒，自此后计时） ----------------
        at(1500, () -> shot(main.getScene(), "A01_登录页.png"));

        at(1700, () -> {
            setByPrompt(main.getScene(), "请输入会员名称", "zhanghan01");
            setByPrompt(main.getScene(), "请输入密码", "Wrong1234");
            fireBtn(main.getScene(), "登 录");
        });
        at(3300, () -> shot(main.getScene(), "A02_登录失败_账号或密码错误.png"));

        at(3500, () -> ViewNavigator.get().showRegister());
        at(4700, () -> {
            Scene sc = main.getScene();
            setByPrompt(sc, "4~20 位", regName);
            setByPrompt(sc, "8~20 位", regPwd);
            setByPrompt(sc, "请再次输入密码", regPwd);
            setByPrompt(sc, "请输入 11 位手机号", "13800001234");
        });
        at(4900, () -> shot(main.getScene(), "A03_注册页_完整字段.png"));
        at(5100, () -> fireBtn(main.getScene(), "注 册"));
        at(6300, () -> {
            Window w = windowByTitle("注册成功");
            if (w != null) shot(w.getScene(), "A04_注册成功_提示弹窗.png");
        });
        at(6450, () -> dismissWindowByTitle("注册成功"));
        at(7600, () -> shot(main.getScene(), "A04b_注册成功_回登录页回填会员名称.png"));

        // ===== demo01（普通用户）主界面 + 非会员拦截 =====
        at(7900, () -> loginAs("demo01", "Demo1234"));
        at(9800, () -> shot(main.getScene(), "A05_主界面_我的会议_普通用户空状态.png"));
        at(10000, () -> currentMain().navigate(MainView.PAGE_CREATE));
        at(11300, () -> {
            setByPrompt(main.getScene(), "请输入 1~50 个字符的会议主题", "项目评审会");
            shot(main.getScene(), "A06_创建会议页_普通用户.png");
        });
        at(11500, () -> fireBtn(main.getScene(), "创建会议"));
        at(13000, () -> {
            Window w = windowByTitle("会员权限提示");
            if (w != null) shot(w.getScene(), "A07_非会员创建会议被拦截_弹窗.png");
        });
        at(13200, () -> clickDialogBtn("会员权限提示", "取消"));

        // ===== zhanghan01（会员，角色A演示账号） =====
        at(13600, () -> loginAs("zhanghan01", "Abc123456"));
        at(15600, () -> shot(main.getScene(), "A08_主界面_我的会议_会员.png"));
        at(15800, () -> currentMain().navigate(MainView.PAGE_CREATE));
        at(17200, () -> {
            setByPrompt(main.getScene(), "请输入 1~50 个字符的会议主题", "项目评审会");
            fireBtn(main.getScene(), "创建会议");
        });
        at(18900, () -> {
            Window w = windowByTitle("会议创建成功");
            if (w != null) shot(w.getScene(), "A09_会议创建成功_9位会议号弹窗.png");
        });
        at(19200, () -> clickDialogBtn("会议创建成功", "进入会议室"));
        at(29000, () -> {
            Window w = windowByTitle("会议室 · ");
            if (w != null) shot(w.getScene(), "A10_会议室_待开始_主持人视角.png");
        });
        at(29400, () -> {
            Window w = windowByTitle("会议室 · ");
            if (w != null) {
                CheckBox cb = checkBox(w.getScene(), "共享屏幕");
                if (cb != null && !cb.isSelected()) cb.fire();
            }
        });
        at(30200, () -> {
            Window w = windowByTitle("会议室 · ");
            if (w != null) fireBtn(w.getScene(), "开始会议");
        });
        at(38000, () -> {
            Window w = windowByTitle("会议室 · ");
            if (w != null) shot(w.getScene(), "A11_会议室_进行中_录制中_屏幕共享与摄像头.png");
        });
        at(38300, () -> {
            Window w = windowByTitle("会议室 · ");
            if (w != null) fireBtn(w.getScene(), "结束会议");
        });
        at(53500, () -> {
            Window w = windowByTitle("会议室 · ");
            if (w != null) shot(w.getScene(), "A12_会议室_已结束_录制已保存.png");
        });
        at(53800, () -> closeRoomWindows());

        // 已结束（纪要已生成）的只读会议室 + 纪要详情
        at(54200, () -> currentMain().openRoom(DONE_NO));
        at(56400, () -> {
            Window w = windowByTitle("会议室 · " + DONE_NO);
            if (w != null) shot(w.getScene(), "A13_会议室_已结束_纪要已生成_只读.png");
        });
        at(56700, () -> {
            Window w = windowByTitle("会议室 · " + DONE_NO);
            if (w != null) w.hide();
        });
        at(57100, () -> currentMain().openMinutesDetail(DONE_NO, "答辩"));
        at(59200, () -> {
            Window w = windowByTitle("会议纪要 · " + DONE_NO);
            if (w != null) shot(w.getScene(), "A14_纪要详情_全文查看.png");
        });
        at(59500, () -> {
            Window w = windowByTitle("会议纪要 · " + DONE_NO);
            if (w != null) w.hide();
        });

        // 纪要查询
        at(60000, () -> currentMain().navigate(MainView.PAGE_MINUTES));
        at(61500, () -> {
            setByPrompt(main.getScene(), "输入一个或多个关键字", "答辩");
            fireBtn(main.getScene(), "查 询");
        });
        at(63300, () -> shot(main.getScene(), "A15_纪要查询_关键字命中.png"));
        at(63600, () -> {
            setByPrompt(main.getScene(), "输入一个或多个关键字", "量子计算");
            fireBtn(main.getScene(), "查 询");
        });
        at(65200, () -> shot(main.getScene(), "A16_纪要查询_无结果空状态.png"));

        // 普通用户（本次新注册账号）充值演示：普通用户 → 三档套餐 → 收银台 → 模拟支付 → 会员生效
        at(65600, () -> loginAs(regName, regPwd));
        at(67600, () -> currentMain().navigate(MainView.PAGE_RECHARGE));
        at(69300, () -> shot(main.getScene(), "A17_会员充值页_普通用户三档套餐.png"));
        at(69600, () -> fireBtn(main.getScene(), "立即充值（模拟支付）"));
        at(71200, () -> {
            Window w = windowByTitle("模拟收银台");
            if (w != null) shot(w.getScene(), "A18_模拟收银台_选择支付方式.png");
        });
        at(71600, () -> clickDialogBtn("模拟收银台", "确认支付"));
        at(72800, () -> {
            Window w = windowByTitle("模拟收银台");
            if (w != null) shot(w.getScene(), "A18b_支付处理中_进度.png");
        });
        at(75000, () -> {
            Window w = windowByTitle("模拟收银台");
            if (w != null) shot(w.getScene(), "A19_支付成功_回执.png");
        });
        at(75300, () -> clickDialogBtn("模拟收银台", "完成"));
        at(77600, () -> shot(main.getScene(), "A20_充值后_会员生效与最近充值记录.png"));

        // 答辩演示：收银台异常分支（选「演示：模拟支付失败」→ 确认支付 → 支付失败态，不落单不扣款 → 关闭）
        at(78200, () -> fireBtn(main.getScene(), "立即充值（模拟支付）"));
        at(79800, () -> {
            Window w = windowByTitle("模拟收银台");
            if (w != null) {
                ComboBox<String> demo = comboBoxByStyle(w.getScene(), "cashier-demo");
                if (demo != null) demo.setValue("演示：模拟支付失败");
            }
        });
        at(80200, () -> clickDialogBtn("模拟收银台", "确认支付"));
        at(82600, () -> {
            Window w = windowByTitle("模拟收银台");
            if (w != null) shot(w.getScene(), "A19b_支付失败_演示分支.png");
        });
        at(83000, () -> clickDialogBtn("模拟收银台", "关闭"));

        // 个人中心 + 加入会议页
        at(83800, () -> currentMain().navigate(MainView.PAGE_PROFILE));
        at(85500, () -> shot(main.getScene(), "A21_个人中心.png"));
        at(85800, () -> currentMain().navigate(MainView.PAGE_JOIN));
        at(87300, () -> {
            setByPrompt(main.getScene(), "请输入 9 位数字会议号", DONE_NO);
            shot(main.getScene(), "A22_加入会议页.png");
        });
        at(88100, () -> finish());

        for (Object[] s : sched) {
            PauseTransition pt = new PauseTransition(Duration.millis((Long) s[0]));
            pt.setOnFinished(e -> Platform.runLater(() -> {
                try { ((Runnable) s[1]).run(); }
                catch (Throwable t) { System.out.println("[SHOT-ERR] @" + s[0] + " " + t); t.printStackTrace(); }
            }));
            pt.play();
        }
        System.out.println("[SHOTS] outDir=" + outDir);
    }

    ComboBox<String> comboBoxByStyle(Scene sc, String styleClass) {
        if (sc == null) {
            return null;
        }
        for (Node n : sc.getRoot().lookupAll(".combo-box")) {
            if (n instanceof ComboBox<?> cb && cb.getStyleClass().contains(styleClass)) {
                @SuppressWarnings("unchecked")
                ComboBox<String> c = (ComboBox<String>) cb;
                return c;
            }
        }
        return null;
    }

    // ---------------------------------------------------------------- helpers
    void finish() {
        System.out.println("[SHOTS] finished");
        try { AppContext.getInstance().shutdown(); } catch (Throwable ignored) {}
        Platform.exit();
        try { Thread.sleep(300); } catch (Exception ignored) {}
        System.exit(0);
    }

    void shot(Scene sc, String name) {
        try {
            if (sc == null) { System.out.println("[SHOT] null scene " + name); return; }
            Parent root = sc.getRoot();
            root.applyCss();
            root.layout();
            WritableImage img = sc.snapshot(null);
            File f = outDir.resolve(name).toFile();
            ImageIO.write(SwingFXUtils.fromFXImage(img, null), "png", f);
            System.out.println("[SHOT] " + name + " " + (int) img.getWidth() + "x" + (int) img.getHeight());
        } catch (Throwable t) {
            System.out.println("[SHOT-ERR] " + name + " " + t);
        }
    }

    Button findBtn(Scene sc, String text) {
        if (sc == null) return null;
        for (Node n : sc.getRoot().lookupAll(".button")) {
            if (n instanceof Button b) {
                String t = b.getText() == null ? "" : b.getText().trim();
                if (t.equals(text.trim()) || t.equals(text)) return b;
            }
        }
        return null;
    }

    void fireBtn(Scene sc, String text) {
        Button b = findBtn(sc, text);
        if (b == null) { System.out.println("[ACT] button not found: " + text); return; }
        b.fire();
    }

    CheckBox checkBox(Scene sc, String text) {
        if (sc == null) return null;
        for (Node n : sc.getRoot().lookupAll(".check-box")) {
            if (n instanceof CheckBox c && text.equals(c.getText())) return c;
        }
        return null;
    }

    void setByPrompt(Scene sc, String promptPart, String value) {
        if (sc == null) return;
        int n = 0;
        for (Node node : sc.getRoot().lookupAll(".text-field")) {
            if (node instanceof TextInputControl t) {
                String p = t.getPromptText() == null ? "" : t.getPromptText();
                if (p.contains(promptPart) && !t.isDisabled() && !t.isEditable() == false) {
                    t.setText(value);
                    n++;
                }
            }
        }
        if (n == 0) System.out.println("[ACT] no input matched prompt: " + promptPart);
        else System.out.println("[ACT] filled '" + promptPart + "' x" + n);
    }

    Window windowByTitle(String part) {
        for (Window w : Window.getWindows()) {
            if (w != main && w.isShowing() && w.getScene() != null) {
                String t = "";
                if (w instanceof Stage s) t = s.getTitle() == null ? "" : s.getTitle();
                else t = w.getScene().getRoot() == null ? "" : "";
                if (t.contains(part)) return w;
            }
        }
        return null;
    }

    void clickDialogBtn(String dialogTitlePart, String btnText) {
        Window w = windowByTitle(dialogTitlePart);
        if (w == null) { System.out.println("[ACT] dialog not found: " + dialogTitlePart); return; }
        Button b = findBtn(w.getScene(), btnText);
        if (b == null) { System.out.println("[ACT] dialog btn not found: " + dialogTitlePart + "/" + btnText); w.hide(); return; }
        b.fire();
    }

    void dismissWindowByTitle(String titlePart) {
        Window w = windowByTitle(titlePart);
        if (w == null) { System.out.println("[ACT] window to dismiss not found: " + titlePart); return; }
        try {
            for (Node n : w.getScene().getRoot().lookupAll(".button")) {
                if (n instanceof Button b) { b.fire(); return; }
            }
        } catch (Throwable ignored) {}
        w.hide();
    }

    void closeRoomWindows() {
        for (Window w : new ArrayList<>(Window.getWindows())) {
            if (w != main && w.isShowing() && w instanceof Stage s && s.getTitle() != null && s.getTitle().startsWith("会议室 · ")) {
                w.hide();
            }
        }
    }

    MainView currentMain() {
        return (MainView) main.getScene().getRoot();
    }

    void loginAs(String name, String pwd) {
        LoginResult lr = AppContext.getInstance().getUserService().login(name, pwd);
        SessionContext.get().applyLoginResult(lr);
        ViewNavigator.get().showMain(lr);
        System.out.println("[ACT] loginAs " + name + " userType=" + lr.user().getUserType() + " msg=" + lr.message());
    }
}
