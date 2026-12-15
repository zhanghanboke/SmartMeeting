import com.wbu.smartmeeting.app.AppContext;
import com.wbu.smartmeeting.model.User;
import com.wbu.smartmeeting.model.dto.LoginResult;
import com.wbu.smartmeeting.model.dto.RegisterRequest;

/** 为两位组员（秦永双、滕轩）在真实 MySQL 中创建普通用户账号并验证登录。 */
public class CreateMembers {
    public static void main(String[] args) throws Exception {
        AppContext.init();
        String[][] ms = {{"qinyongshuang", "Qys123456", "13900000021"}, {"tengxuan", "Teng1234", "13900000024"}};
        for (String[] m : ms) {
            try {
                User u = AppContext.getInstance().getUserService().register(new RegisterRequest(m[0], m[1], m[1], m[2]));
                System.out.println("[member] created " + m[0] + " id=" + u.getId() + " type=" + u.getUserType());
            } catch (Throwable t) {
                System.out.println("[member] register " + m[0] + " -> " + t.getMessage());
            }
        }
        for (String[] m : ms) {
            try {
                LoginResult r = AppContext.getInstance().getUserService().login(m[0], m[1]);
                System.out.println("[member] login OK " + m[0] + " type=" + r.user().getUserType() + " msg=" + r.message());
            } catch (Throwable t) {
                System.out.println("[member] login FAIL " + m[0] + " -> " + t.getMessage());
            }
        }
        System.exit(0);
    }
}
