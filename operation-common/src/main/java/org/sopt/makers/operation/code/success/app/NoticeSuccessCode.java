package org.sopt.makers.operation.code.success.app;

import static org.springframework.http.HttpStatus.OK;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.sopt.makers.operation.code.success.SuccessCode;
import org.springframework.http.HttpStatus;

@RequiredArgsConstructor
@Getter
public enum NoticeSuccessCode implements SuccessCode {
    SUCCESS_GET_NOTICE(OK, "공지 상세 조회 성공"),
    ;

    private final HttpStatus status;
    private final String message;
}
