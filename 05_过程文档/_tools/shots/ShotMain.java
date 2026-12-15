import javafx.application.Application;

/**
 * 界面截图驱动器（真实启动应用 + 按时间线驱动界面操作 → 对真实 JavaFX Scene 做 snapshot 存 PNG）。
 */
public class ShotMain {
    public static void main(String[] args) {
        Application.launch(ShotApp.class, args);
    }
}
