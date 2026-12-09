package org.sopt.makers.operation.notice.repository;

import static java.util.Objects.nonNull;
import static org.sopt.makers.operation.alarm.domain.QAlarm.alarm;
import static org.sopt.makers.operation.notice.domain.QNotice.notice;

import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.jpa.impl.JPAQueryFactory;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.sopt.makers.operation.alarm.domain.AlarmStatus;
import org.sopt.makers.operation.alarm.domain.AlarmType;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class NoticeRepositoryImpl implements NoticeCustomRepository {

    private final JPAQueryFactory queryFactory;

    @Override
    public List<NoticeWithAlarm> findOrderByCreatedAt(
            Integer generation, AlarmStatus status, LocalDateTime now, Pageable pageable
    ) {
        return queryFactory
                .select(notice, alarm)
                .from(notice)
                .join(alarm).on(firstSendOf())
                .where(
                        notice.deletedAt.isNull(),
                        generationEq(generation),
                        statusAt(status, now)
                )
                .orderBy(notice.createdAt.desc(), notice.id.desc())
                .offset(pageable.getOffset())
                .limit(pageable.getPageSize())
                .fetch()
                .stream()
                .map(tuple -> new NoticeWithAlarm(tuple.get(notice), tuple.get(alarm)))
                .toList();
    }

    @Override
    public int count(Integer generation, AlarmStatus status, LocalDateTime now) {
        Long count = queryFactory
                .select(notice.count())
                .from(notice)
                .join(alarm).on(firstSendOf())
                .where(
                        notice.deletedAt.isNull(),
                        generationEq(generation),
                        statusAt(status, now)
                )
                .fetchOne();
        return nonNull(count) ? Math.toIntExact(count) : 0;
    }

    /** 공지의 첫 발송만 붙인다. 리마인드 행까지 붙이면 공지가 여러 줄로 나온다. */
    private BooleanExpression firstSendOf() {
        return alarm.noticeId.eq(notice.id).and(alarm.isReminder.isFalse());
    }

    private BooleanExpression generationEq(Integer generation) {
        return nonNull(generation) ? alarm.target.generation.eq(generation) : null;
    }

    /** {@code Alarm.statusAt(now)}과 같은 기준. 예약은 상태값이 아니라 예약 시각으로 나눈다. */
    private BooleanExpression statusAt(AlarmStatus status, LocalDateTime now) {
        if (status == null) {
            return null;
        }
        BooleanExpression notFailed = alarm.status.ne(AlarmStatus.FAILED);
        BooleanExpression waitingToSend = alarm.type.eq(AlarmType.RESERVED).and(alarm.intendedAt.gt(now));
        return switch (status) {
            case SCHEDULED -> notFailed.and(waitingToSend);
            case COMPLETED -> notFailed.and(waitingToSend.not());
            case FAILED -> alarm.status.eq(AlarmStatus.FAILED);
        };
    }
}
