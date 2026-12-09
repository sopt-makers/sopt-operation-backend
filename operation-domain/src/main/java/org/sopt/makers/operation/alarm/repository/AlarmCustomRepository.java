package org.sopt.makers.operation.alarm.repository;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import org.sopt.makers.operation.alarm.domain.Alarm;
import org.sopt.makers.operation.alarm.domain.AlarmStatus;
import org.springframework.data.domain.Pageable;

public interface AlarmCustomRepository {
    List<Alarm> findOrderByCreatedDate(Integer generation, AlarmStatus status, Pageable pageable);

    int count(Integer generation, AlarmStatus status);

    /** 공지별 리마인드 횟수와 마지막 리마인드 시각. 리마인드가 없는 공지는 결과에 없다. */
    Map<Long, NoticeReminderSummary> findReminderSummaries(Collection<Long> noticeIds);
}
