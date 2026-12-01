package org.sopt.makers.operation.app.notice.api;

import static org.sopt.makers.operation.code.success.app.NoticeSuccessCode.SUCCESS_GET_NOTICE;

import java.security.Principal;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.sopt.makers.operation.app.notice.service.AppNoticeService;
import org.sopt.makers.operation.authentication.AdminAuthentication;
import org.sopt.makers.operation.authentication.MakersAuthentication;
import org.sopt.makers.operation.dto.BaseResponse;
import org.sopt.makers.operation.util.ApiResponseUtil;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/app/notices")
public class AppNoticeApiController implements AppNoticeApi {

    private final AppNoticeService appNoticeService;

    @Override
    @GetMapping("/{noticeId}")
    public ResponseEntity<BaseResponse<?>> getNotice(@NonNull Principal principal, @PathVariable long noticeId) {
        return ApiResponseUtil.success(SUCCESS_GET_NOTICE, appNoticeService.getNotice(extractUserId(principal), noticeId));
    }

    /** 출석 API(AppAttendanceApiController)와 같은 방식으로 사용자 ID를 꺼낸다. */
    private long extractUserId(Principal principal) {
        if (principal instanceof MakersAuthentication makers) {
            return Long.parseLong(makers.getUserId());
        }
        if (principal instanceof AdminAuthentication admin) {
            return (Long) admin.getPrincipal();
        }
        return Long.parseLong(principal.getName());
    }
}
