package org.sopt.makers.operation.alarm.repository;

import java.util.Optional;
import org.sopt.makers.operation.alarm.domain.Alarm;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AlarmRepository extends JpaRepository<Alarm, Long>, AlarmCustomRepository {

    /**
     * 공지의 첫 발송. 첫 발송은 공지당 하나다(alarms.notice_id 부분 UNIQUE 인덱스, is_reminder = false).
     * 리마인드 행은 빼고 찾는다. 공지의 발송 상태·수정·삭제·앱 수신자 확인은 모두 첫 발송을 기준으로 한다.
     */
    Optional<Alarm> findByNoticeIdAndIsReminderFalse(Long noticeId);
}
