package org.sopt.makers.operation.code.failure;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.NOT_FOUND;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@RequiredArgsConstructor
@Getter
public enum NoticeFailureCode implements FailureCode {
    // 400
    INVALID_NOTICE_IMAGE_COUNT(BAD_REQUEST, "공지 이미지는 최대 6장까지 첨부할 수 있습니다."),
    INVALID_NOTICE_IMAGE_URL(BAD_REQUEST, "업로드하지 않은 이미지 주소입니다."),
    INVALID_NOTICE_IMAGE_TYPE(BAD_REQUEST, "지원하지 않는 이미지 형식입니다. (png, jpeg, webp)"),
    INVALID_NOTICE_LINK(BAD_REQUEST, "링크 종류와 링크 주소가 맞지 않습니다."),
    INVALID_NOTICE_SEND_TYPE(BAD_REQUEST, "예약 발송에는 발송 일시가 필요합니다."),
    INVALID_NOTICE_SCHEDULE_FORMAT(BAD_REQUEST, "발송 일시 형식이 맞지 않습니다."),
    INVALID_NOTICE_SCHEDULE_TIME(BAD_REQUEST, "발송 일시는 지금으로부터 1분 뒤보다 늦어야 합니다."),
    INVALID_NOTICE_TITLE_LENGTH(BAD_REQUEST, "공지 제목은 20자까지 쓸 수 있습니다."),
    INVALID_NOTICE_SCHEDULE_TIME_WINDOW(BAD_REQUEST, "예약 발송은 08:00부터 20:59까지만 할 수 있습니다."),
    INVALID_NOTICE_TARGET_COUNT_TYPE(BAD_REQUEST, "CSV 대상 인원은 첨부한 목록의 인원입니다. 인원 조회는 활동 회원과 전체 발송만 받습니다."),
    INVALID_NOTICE_TARGET(BAD_REQUEST, "발송 대상이 올바르지 않습니다. CSV는 대상이 필요하고, 전체 발송에는 파트를 지정할 수 없습니다."),
    NOTICE_ALREADY_SENT(BAD_REQUEST, "이미 발송된 공지입니다. 발송 일시는 바꿀 수 없습니다."),
    NOTICE_NOT_SENT(BAD_REQUEST, "발송되지 않은 공지는 리마인드할 수 없습니다."),
    NOTICE_SENDING_SOON(BAD_REQUEST, "발송 1분 전부터는 수정하거나 삭제할 수 없습니다. 발송 뒤에 수정해 주세요."),
    // 404
    NOT_FOUND_NOTICE(NOT_FOUND, "공지가 존재하지 않습니다."),
    ;

    private final HttpStatus status;
    private final String message;
}
