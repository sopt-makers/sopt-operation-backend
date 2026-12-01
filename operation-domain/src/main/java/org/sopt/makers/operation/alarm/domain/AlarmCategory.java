package org.sopt.makers.operation.alarm.domain;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum AlarmCategory {
    NOTICE("공지"),
    NEWS("소식"),
    /** 임원진 공식 공지. 공지(notices)와 연결된 발송에만 쓴다. 앱은 noticeId로 공지 상세를 연다. */
    OFFICIAL_NOTICE("공식 공지");

    private final String name;
}
