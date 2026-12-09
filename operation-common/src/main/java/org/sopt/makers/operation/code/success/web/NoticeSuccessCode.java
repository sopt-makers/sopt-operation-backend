package org.sopt.makers.operation.code.success.web;

import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.OK;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.sopt.makers.operation.code.success.SuccessCode;
import org.springframework.http.HttpStatus;

@RequiredArgsConstructor
@Getter
public enum NoticeSuccessCode implements SuccessCode {
    // 200
    SUCCESS_GET_NOTICE(OK, "공지 상세 조회 성공"),
    SUCCESS_GET_NOTICES(OK, "공지 리스트 조회 성공"),
    SUCCESS_UPDATE_NOTICE(OK, "공지 수정 성공"),
    SUCCESS_DELETE_NOTICE(OK, "공지 삭제 성공"),
    SUCCESS_CREATE_NOTICE_IMAGE_UPLOAD_URL(OK, "공지 이미지 업로드 URL 발급 성공"),
    SUCCESS_GET_NOTICE_TARGET_COUNT(OK, "공지 발송 대상 인원 조회 성공"),
    // 201
    SUCCESS_SEND_NOTICE(CREATED, "공지 즉시 발송 성공"),
    SUCCESS_SCHEDULE_NOTICE(CREATED, "공지 예약 발송 성공"),
    SUCCESS_SEND_NOTICE_REMINDER(CREATED, "공지 리마인드 발송 성공"),
    ;

    private final HttpStatus status;
    private final String message;
}
