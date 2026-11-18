package vn.stagepass.core.user;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.stagepass.core.config.AppProperties;

/** Khi khởi động: cấp quyền quản trị cho các tài khoản đã đăng ký có email trong stagepass.admin-emails. */
@Component
class AdminBootstrap implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final UserRepository users;
    private final AppProperties props;

    AdminBootstrap(UserRepository users, AppProperties props) {
        this.users = users;
        this.props = props;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (props.adminEmails().isEmpty()) return;
        for (User u : users.findToPromote(props.adminEmails())) {
            u.setRole(User.Role.ADMIN);
            log.info("Cấp quyền quản trị cho @{}", u.getUsername());
        }
    }
}
