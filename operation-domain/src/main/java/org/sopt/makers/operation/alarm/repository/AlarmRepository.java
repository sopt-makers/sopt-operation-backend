package org.sopt.makers.operation.alarm.repository;

import java.util.Optional;
import org.sopt.makers.operation.alarm.domain.Alarm;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AlarmRepository extends JpaRepository<Alarm, Long>, AlarmCustomRepository {

    /** 공지의 발송 정보. 공지 하나에 발송은 하나다(alarms.notice_id 부분 UNIQUE 인덱스). */
    Optional<Alarm> findByNoticeId(Long noticeId);
}
