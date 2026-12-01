package org.sopt.makers.operation.notice.repository;

import org.sopt.makers.operation.alarm.domain.Alarm;
import org.sopt.makers.operation.notice.domain.Notice;

public record NoticeWithAlarm(Notice notice, Alarm alarm) {
}
