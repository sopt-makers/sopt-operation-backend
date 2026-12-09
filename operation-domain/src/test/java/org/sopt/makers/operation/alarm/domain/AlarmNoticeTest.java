package org.sopt.makers.operation.alarm.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 공지 기능이 쓰는 Alarm 판단 로직. */
class AlarmNoticeTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 29, 12, 0);
    private static final AlarmContent CONTENT = AlarmContent.withoutLink("제목", "본문", AlarmCategory.NOTICE);

    @Test
    void 예약_시각_전이면_발송_대기다() {
        Alarm alarm = Alarm.scheduled(AlarmTarget.all(36), CONTENT, NOW.plusHours(1));

        assertThat(alarm.isWaitingToSend(NOW)).isTrue();
        assertThat(alarm.isSent(NOW)).isFalse();
    }

    @Test
    void 예약_시각이_지나면_상태_콜백이_없어도_발송된_것으로_본다() {
        Alarm alarm = Alarm.scheduled(AlarmTarget.all(36), CONTENT, NOW.minusMinutes(1));

        assertThat(alarm.isScheduled()).isTrue();
        assertThat(alarm.isWaitingToSend(NOW)).isFalse();
        assertThat(alarm.isSent(NOW)).isTrue();
    }

    @Test
    void 화면_상태는_예약_시각이_지나면_발송_완료다() {
        Alarm alarm = Alarm.scheduled(AlarmTarget.all(36), CONTENT, NOW.plusHours(1));

        assertThat(alarm.statusAt(NOW)).isEqualTo(AlarmStatus.SCHEDULED);
        assertThat(alarm.statusAt(NOW.plusHours(2))).isEqualTo(AlarmStatus.COMPLETED);
        assertThat(alarm.getStatus()).isEqualTo(AlarmStatus.SCHEDULED);
    }

    @Test
    void 상태가_먼저_COMPLETED로_바뀌어도_예약_시각_전이면_발송_대기다() {
        Alarm alarm = Alarm.scheduled(AlarmTarget.all(36), CONTENT, NOW.plusHours(1));

        alarm.updateStatusToComplete(NOW);

        assertThat(alarm.isWaitingToSend(NOW)).isTrue();
        assertThat(alarm.isSent(NOW)).isFalse();
        assertThat(alarm.statusAt(NOW)).isEqualTo(AlarmStatus.SCHEDULED);
    }

    @Test
    void 즉시_발송은_발송된_것이다() {
        Alarm alarm = Alarm.instant(AlarmTarget.all(36), CONTENT);

        assertThat(alarm.isSent(NOW)).isTrue();
        assertThat(alarm.isWaitingToSend(NOW)).isFalse();
    }

    @Test
    void 공지를_연결하면_공지_발송이다() {
        Alarm alarm = Alarm.instant(AlarmTarget.all(36), CONTENT);
        assertThat(alarm.isNoticeAlarm()).isFalse();

        alarm.linkNotice(7L);

        assertThat(alarm.isNoticeAlarm()).isTrue();
        assertThat(alarm.getNoticeId()).isEqualTo(7L);
    }

    @Test
    void 전체_발송은_targets와_관계없이_모두_받는다() {
        AlarmTarget target = AlarmTarget.partialForAll(36, AlarmTargetPart.SERVER, List.of("1"));

        assertThat(target.includes("999")).isTrue();
    }

    @Test
    void 활동_회원과_CSV_발송은_targets에_있는_사람만_받는다() {
        AlarmTarget active = AlarmTarget.partialForActive(36, AlarmTargetPart.SERVER, List.of("1", "2"));
        AlarmTarget csv = AlarmTarget.partialForCsv(36, List.of("3"));

        assertThat(active.includes("2")).isTrue();
        assertThat(active.includes("3")).isFalse();
        assertThat(csv.includes("3")).isTrue();
        assertThat(csv.includes("1")).isFalse();
    }

    @Test
    void targets가_비어_있으면_아무도_받지_않는다() {
        AlarmTarget csv = AlarmTarget.partialForCsv(36, null);

        assertThat(csv.includes("1")).isFalse();
    }

    @Test
    void 리마인드는_첫_발송의_대상을_복사한_즉시_발송이다() {
        AlarmTarget target = AlarmTarget.partialForActive(36, AlarmTargetPart.SERVER, new java.util.ArrayList<>(List.of("1", "2")));
        Alarm firstSend = Alarm.scheduled(target, CONTENT, NOW.minusHours(1));
        firstSend.linkNotice(10L);

        Alarm reminder = Alarm.noticeReminder(firstSend, CONTENT);
        target.getTargetIds().add("3"); // 첫 발송 목록을 바꿔도 리마인드 사본은 그대로다

        assertThat(reminder.isReminder()).isTrue();
        assertThat(firstSend.isReminder()).isFalse();
        assertThat(reminder.getNoticeId()).isEqualTo(10L);
        assertThat(reminder.getType()).isEqualTo(AlarmType.INSTANT);
        assertThat(reminder.getTarget()).isNotSameAs(target);
        assertThat(reminder.getTarget().getTargetIds()).containsExactly("1", "2");
        assertThat(reminder.getTarget().getTargetType()).isEqualTo(AlarmTargetType.ACTIVE);
        assertThat(reminder.getTarget().getTargetPart()).isEqualTo(AlarmTargetPart.SERVER);
        assertThat(reminder.getTarget().getSendAction()).isEqualTo(AlarmSendAction.SEND);
        assertThat(reminder.getTarget().getGeneration()).isEqualTo(36);
    }

    @Test
    void 실패_콜백을_받으면_FAILED가_되고_다시_받아도_FAILED다() {
        Alarm alarm = Alarm.scheduled(AlarmTarget.all(36), CONTENT, NOW.minusMinutes(1));

        alarm.updateStatusToFailed();
        alarm.updateStatusToFailed();

        assertThat(alarm.getStatus()).isEqualTo(AlarmStatus.FAILED);
        assertThat(alarm.isSent(NOW)).isFalse();
        assertThat(alarm.statusAt(NOW)).isEqualTo(AlarmStatus.FAILED);
    }
}
