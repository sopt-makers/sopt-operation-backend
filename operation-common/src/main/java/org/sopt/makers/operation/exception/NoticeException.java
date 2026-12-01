package org.sopt.makers.operation.exception;

import lombok.Getter;
import org.sopt.makers.operation.code.failure.FailureCode;
import org.sopt.makers.operation.code.failure.NoticeFailureCode;

@Getter
public class NoticeException extends RuntimeException {
    private final FailureCode failureCode;

    public NoticeException(NoticeFailureCode failureCode) {
        super("[NoticeException] : " + failureCode.getMessage());
        this.failureCode = failureCode;
    }
}
