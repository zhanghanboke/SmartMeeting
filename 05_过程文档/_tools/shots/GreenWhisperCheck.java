import com.wbu.smartmeeting.app.AppContext;
import com.wbu.smartmeeting.model.Minutes;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.TimeUnit;

/** 绿色版端到端校验：用内置便携 Python + 模型，通过完整 MinutesService 流程生成会议纪要。工作目录=绿色版根目录。 */
public class GreenWhisperCheck {
    public static void main(String[] args) throws Exception {
        AppContext.init();
        try {
            Path src = Paths.get(args[0]);
            Files.createDirectories(Paths.get("recordings"));
            Files.copy(src, Paths.get("recordings", "meeting_297706542.mp4"), StandardCopyOption.REPLACE_EXISTING);
            Minutes m = AppContext.getInstance().getMinutesService().generateAsync("297706542").get(180, TimeUnit.SECONDS);
            System.out.println("[green-whisper] status=" + m.getStatus() + " wordCount=" + m.getWordCount()
                    + " transcribeMs=" + m.getTranscribeMs() + " model=" + m.getModel()
                    + " file=" + m.getFilePath() + " err=" + m.getErrorMsg());
        } catch (Throwable t) {
            System.out.println("[green-whisper] ERROR " + t);
            t.printStackTrace();
        }
        try { AppContext.getInstance().shutdown(); } catch (Throwable ignored) {}
        System.exit(0);
    }
}
