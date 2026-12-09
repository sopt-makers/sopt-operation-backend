package org.sopt.makers.operation.app.notice.service;

import static org.sopt.makers.operation.code.failure.NoticeFailureCode.NOT_FOUND_NOTICE;

import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.sopt.makers.operation.alarm.repository.AlarmRepository;
import org.sopt.makers.operation.app.notice.dto.response.AppNoticeGetResponse;
import org.sopt.makers.operation.exception.NoticeException;
import org.sopt.makers.operation.notice.domain.Notice;
import org.sopt.makers.operation.notice.repository.NoticeRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AppNoticeServiceImpl implements AppNoticeService {

    private final NoticeRepository noticeRepository;
    private final AlarmRepository alarmRepository;

    /**
     * 받은 사람만 볼 수 있다. 없음·삭제됨·발송 전·대상 아님은 모두 같은 404로 응답해
     * 공지가 있는지조차 드러내지 않는다.
     * 앱 알림함(app_prod)은 operation이 볼 수 없어서, 발송 대상(alarms.targets)으로 수신자를 확인한다.
     * 리마인드는 첫 발송과 대상이 같으므로 첫 발송만 본다.
     */
    @Override
    @Transactional(readOnly = true)
    public AppNoticeGetResponse getNotice(long userId, long noticeId) {
        Notice notice = noticeRepository.findByIdAndDeletedAtIsNull(noticeId)
                .orElseThrow(() -> new NoticeException(NOT_FOUND_NOTICE));
        LocalDateTime now = LocalDateTime.now();
        alarmRepository.findByNoticeIdAndIsReminderFalse(noticeId)
                .filter(alarm -> alarm.isSent(now))
                .filter(alarm -> alarm.getTarget().includes(String.valueOf(userId)))
                .orElseThrow(() -> new NoticeException(NOT_FOUND_NOTICE));
        return AppNoticeGetResponse.of(notice);
    }
}
