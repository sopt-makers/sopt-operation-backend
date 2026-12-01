package org.sopt.makers.operation.notice.repository;

import java.time.LocalDateTime;
import java.util.List;
import org.sopt.makers.operation.alarm.domain.AlarmStatus;
import org.springframework.data.domain.Pageable;

public interface NoticeCustomRepository {

    /**
     * 삭제되지 않은 공지를 발송 정보와 함께 최신순으로 조회한다.
     * 상태 필터는 {@code Alarm.statusAt(now)}와 같은 기준이다. 예약 시각이 지난 예약은 발송 완료로 본다.
     */
    List<NoticeWithAlarm> findOrderByCreatedAt(
            Integer generation, AlarmStatus status, LocalDateTime now, Pageable pageable);

    int count(Integer generation, AlarmStatus status, LocalDateTime now);
}
