package org.sopt.makers.operation.alarm.repository;

import java.time.LocalDateTime;

/** 공지 하나의 리마인드 발송 횟수와 마지막 리마인드 시각. 리마인드가 없으면 {@link #NONE}. */
public record NoticeReminderSummary(long count, LocalDateTime lastRemindedAt) {
    public static final NoticeReminderSummary NONE = new NoticeReminderSummary(0, null);
}
