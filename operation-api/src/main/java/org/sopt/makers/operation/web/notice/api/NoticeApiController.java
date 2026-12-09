package org.sopt.makers.operation.web.notice.api;

import static org.sopt.makers.operation.code.success.web.NoticeSuccessCode.SUCCESS_CREATE_NOTICE_IMAGE_UPLOAD_URL;
import static org.sopt.makers.operation.code.success.web.NoticeSuccessCode.SUCCESS_DELETE_NOTICE;
import static org.sopt.makers.operation.code.success.web.NoticeSuccessCode.SUCCESS_GET_NOTICE;
import static org.sopt.makers.operation.code.success.web.NoticeSuccessCode.SUCCESS_GET_NOTICES;
import static org.sopt.makers.operation.code.success.web.NoticeSuccessCode.SUCCESS_GET_NOTICE_TARGET_COUNT;
import static org.sopt.makers.operation.code.success.web.NoticeSuccessCode.SUCCESS_SCHEDULE_NOTICE;
import static org.sopt.makers.operation.code.success.web.NoticeSuccessCode.SUCCESS_SEND_NOTICE;
import static org.sopt.makers.operation.code.success.web.NoticeSuccessCode.SUCCESS_SEND_NOTICE_REMINDER;
import static org.sopt.makers.operation.code.success.web.NoticeSuccessCode.SUCCESS_UPDATE_NOTICE;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.sopt.makers.operation.alarm.domain.AlarmStatus;
import org.sopt.makers.operation.alarm.domain.AlarmTargetPart;
import org.sopt.makers.operation.alarm.domain.AlarmTargetType;
import org.sopt.makers.operation.dto.BaseResponse;
import org.sopt.makers.operation.util.ApiResponseUtil;
import org.sopt.makers.operation.web.notice.dto.request.NoticeCreateRequest;
import org.sopt.makers.operation.web.notice.dto.request.NoticeImageUploadUrlRequest;
import org.sopt.makers.operation.web.notice.dto.request.NoticeUpdateRequest;
import org.sopt.makers.operation.web.notice.dto.response.NoticeCreateResponse;
import org.sopt.makers.operation.web.notice.service.NoticeService;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/notices")
public class NoticeApiController implements NoticeApi {

    private final NoticeService noticeService;

    @Override
    @PostMapping("/images/presigned-url")
    public ResponseEntity<BaseResponse<?>> createImageUploadUrls(
            @Valid @RequestBody NoticeImageUploadUrlRequest request
    ) {
        return ApiResponseUtil.success(
                SUCCESS_CREATE_NOTICE_IMAGE_UPLOAD_URL, noticeService.createImageUploadUrls(request));
    }

    @Override
    @PostMapping
    public ResponseEntity<BaseResponse<?>> createNotice(@Valid @RequestBody NoticeCreateRequest request) {
        NoticeCreateResponse response = noticeService.createNotice(request, currentAdminId());
        return ApiResponseUtil.success(request.isReserved() ? SUCCESS_SCHEDULE_NOTICE : SUCCESS_SEND_NOTICE, response);
    }

    @Override
    @GetMapping
    public ResponseEntity<BaseResponse<?>> getNotices(
            @RequestParam(required = false) Integer generation,
            @RequestParam(required = false) AlarmStatus status,
            Pageable pageable
    ) {
        return ApiResponseUtil.success(SUCCESS_GET_NOTICES, noticeService.getNotices(generation, status, pageable));
    }

    @Override
    @GetMapping("/target-count")
    public ResponseEntity<BaseResponse<?>> getTargetCount(
            @RequestParam AlarmTargetType targetType,
            @RequestParam(required = false) AlarmTargetPart part
    ) {
        return ApiResponseUtil.success(SUCCESS_GET_NOTICE_TARGET_COUNT, noticeService.getTargetCount(targetType, part));
    }

    @Override
    @GetMapping("/{noticeId}")
    public ResponseEntity<BaseResponse<?>> getNotice(@PathVariable long noticeId) {
        return ApiResponseUtil.success(SUCCESS_GET_NOTICE, noticeService.getNotice(noticeId));
    }

    @Override
    @PutMapping("/{noticeId}")
    public ResponseEntity<BaseResponse<?>> updateNotice(
            @PathVariable long noticeId,
            @Valid @RequestBody NoticeUpdateRequest request
    ) {
        noticeService.updateNotice(noticeId, request, currentAdminId());
        return ApiResponseUtil.success(SUCCESS_UPDATE_NOTICE);
    }

    @Override
    @DeleteMapping("/{noticeId}")
    public ResponseEntity<BaseResponse<?>> deleteNotice(@PathVariable long noticeId) {
        noticeService.deleteNotice(noticeId);
        return ApiResponseUtil.success(SUCCESS_DELETE_NOTICE);
    }

    @Override
    @PostMapping("/{noticeId}/reminders")
    public ResponseEntity<BaseResponse<?>> sendReminder(@PathVariable long noticeId) {
        noticeService.sendReminder(noticeId);
        return ApiResponseUtil.success(SUCCESS_SEND_NOTICE_REMINDER);
    }

    /**
     * 요청한 관리자 id. AdminApiController(비밀번호 변경)와 같은 방식으로 꺼낸다.
     * 어드민 경로에 권한 검사가 아직 없어, 관리자가 아닌 토큰이면 사용자 id가 들어갈 수 있다.
     */
    private static Long currentAdminId() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        return Long.parseLong(authentication.getPrincipal().toString());
    }
}
