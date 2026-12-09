package org.sopt.makers.operation.alarm.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Entity;
import jakarta.persistence.Embedded;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;

import lombok.Getter;
import lombok.Builder;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

import org.sopt.makers.operation.common.domain.BaseEntity;

import java.time.LocalDateTime;
import java.util.Objects;

import static lombok.AccessLevel.PRIVATE;
import static lombok.AccessLevel.PROTECTED;

@Getter
@Entity
@Table(name = "alarms")
@Builder(access = PRIVATE)
@NoArgsConstructor(access = PROTECTED)
@AllArgsConstructor(access = PRIVATE)
public class Alarm extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    private AlarmStatus status;

    @Enumerated(EnumType.STRING)
    private AlarmType type;

    @Embedded
    private AlarmTarget target;

    @Embedded
    private AlarmContent content;

    private LocalDateTime intendedAt;

    private LocalDateTime sendAt;

    /** 공식 공지의 발송이면 공지 ID, 일반 알림이면 null. */
    @Column(name = "notice_id")
    private Long noticeId;

    /**
     * 공식 공지의 리마인드 발송이면 true. 첫 발송은 공지당 하나(uk_alarms_notice_id는 is_reminder = false 행만 본다)이고,
     * 리마인드는 같은 공지에 여러 행으로 쌓인다. 공지의 발송 상태·수정·삭제는 첫 발송만 기준으로 한다.
     */
    @Column(name = "is_reminder", nullable = false)
    private boolean isReminder;

    public static Alarm instant(AlarmTarget target, AlarmContent content) {
        return Alarm.builder()
                .status(AlarmStatus.COMPLETED)
                .type(AlarmType.INSTANT)
                .target(target)
                .content(content)
                .intendedAt(LocalDateTime.now())
                .build();
    }

    public static Alarm scheduled(AlarmTarget target, AlarmContent content, LocalDateTime intendedAt) {
        return Alarm.builder()
                .status(AlarmStatus.SCHEDULED)
                .type(AlarmType.RESERVED)
                .target(target)
                .content(content)
                .intendedAt(intendedAt)
                .build();
    }

    /**
     * 발송된 공지의 리마인드. 첫 발송과 같은 대상에게 즉시 발송한다.
     * 대상은 첫 발송 때 풀어 둔 targets를 그대로 쓴다(다시 계산하지 않는다).
     */
    public static Alarm noticeReminder(Alarm firstSend, AlarmContent content) {
        return Alarm.builder()
                .status(AlarmStatus.COMPLETED)
                .type(AlarmType.INSTANT)
                .target(AlarmTarget.copyOf(firstSend.getTarget()))
                .content(content)
                .intendedAt(LocalDateTime.now())
                .noticeId(firstSend.getNoticeId())
                .isReminder(true)
                .build();
    }

    /**
     * 예약 발송 실패 콜백을 받을 수 있는 알림인지. push는 예약 발송이 실행된 뒤 성공·실패 콜백 중 하나만 보낸다.
     * - 예약 발송이고 리마인드가 아니다(즉시 발송·리마인드는 실패하면 요청 안에서 롤백된다)
     * - 예약 시각이 지났다(아직 나가지 않은 발송이 실패할 수는 없다)
     * - 성공 콜백(COMPLETED)을 받지 않았다
     * 콜백 경로는 인증 없이 열려 있어, 이 조건으로 발송된 공지를 임의로 FAILED(앱 상세 404)로 바꾸는 것을 줄인다.
     * 이미 FAILED면 true다(콜백 재시도).
     */
    public boolean canReceiveFailureCallback(LocalDateTime now) {
        return AlarmType.RESERVED.equals(this.type)
                && !this.isReminder
                && !this.intendedAt.isAfter(now)
                && !AlarmStatus.COMPLETED.equals(this.status);
    }

    /** push가 예약 발송 실패를 알려 왔을 때. 이미 FAILED여도 그대로 둔다. 호출 전에 {@link #canReceiveFailureCallback}을 본다. */
    public void updateStatusToFailed() {
        this.status = AlarmStatus.FAILED;
    }

    public void updateStatusToComplete(LocalDateTime successAt) {
        this.status = AlarmStatus.COMPLETED;
        this.sendAt = successAt;
    }

    public void linkNotice(long noticeId) {
        this.noticeId = noticeId;
    }

    public boolean isScheduled() {
        return AlarmStatus.SCHEDULED.equals(this.status);
    }

    public boolean isCompleted() {
        return AlarmStatus.COMPLETED.equals(this.status);
    }

    /**
     * 아직 발송되지 않은 예약인지. 상태값(status)이 아니라 예약 발송 여부와 예약 시각으로만 판단한다.
     * - 예약 시각이 지나면 상태 콜백(PATCH)이 늦거나 실패해도 이미 발송된 것으로 본다.
     * - 상태값은 외부(push) 콜백이 바꾸는 값이라, 발송 전·후 판정과 예약 취소·수정 여부를 이 값에 맡기지 않는다.
     */
    public boolean isWaitingToSend(LocalDateTime now) {
        return AlarmType.RESERVED.equals(this.type) && this.intendedAt.isAfter(now);
    }

    /** 사용자에게 발송된 알림인지. 즉시 발송이거나 예약 시각이 지난 예약이다. 실패로 기록된 알림은 뺀다. */
    public boolean isSent(LocalDateTime now) {
        return !isWaitingToSend(now) && !AlarmStatus.FAILED.equals(this.status);
    }

    /** 화면에 보여줄 상태. {@link #isWaitingToSend}와 같은 기준이다. */
    public AlarmStatus statusAt(LocalDateTime now) {
        if (AlarmStatus.FAILED.equals(this.status)) {
            return AlarmStatus.FAILED;
        }
        return isWaitingToSend(now) ? AlarmStatus.SCHEDULED : AlarmStatus.COMPLETED;
    }

    public boolean isNoticeAlarm() {
        return Objects.nonNull(this.noticeId);
    }

    /** 발송 전 예약 알림의 푸시 문구와 발송 시각을 바꾼다. */
    public void reschedule(AlarmContent content, LocalDateTime intendedAt) {
        this.content = content;
        this.intendedAt = intendedAt;
    }

}
