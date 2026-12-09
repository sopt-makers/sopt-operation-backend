package org.sopt.makers.operation.web.notice.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.sopt.makers.operation.authentication.AdminAuthentication;
import org.sopt.makers.operation.authentication.MakersAuthentication;

class NoticeApiControllerTest {

    @Test
    void 관리자_토큰이면_관리자_id를_쓴다() {
        assertThat(NoticeApiController.adminIdOf(new AdminAuthentication(7L, null, null))).isEqualTo(7L);
    }

    @Test
    void 앱_토큰이면_사용자_id를_관리자_id로_쓰지_않는다() {
        assertThat(NoticeApiController.adminIdOf(new MakersAuthentication("7", List.of()))).isNull();
        assertThat(NoticeApiController.adminIdOf(null)).isNull();
    }
}
