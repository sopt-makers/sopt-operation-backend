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
