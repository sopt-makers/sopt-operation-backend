package org.sopt.makers.operation.alarm.repository;

import static java.util.Objects.nonNull;
import static org.sopt.makers.operation.alarm.domain.QAlarm.alarm;

import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.jpa.impl.JPAQueryFactory;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.sopt.makers.operation.alarm.domain.Alarm;
import org.sopt.makers.operation.alarm.domain.AlarmStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class AlarmRepositoryImpl implements AlarmCustomRepository {
    private final JPAQueryFactory queryFactory;

    @Override
    public List<Alarm> findOrderByCreatedDate(Integer generation, AlarmStatus status, Pageable pageable) {
        return queryFactory
                .selectFrom(alarm)
                .where(
                        alarm.noticeId.isNull(),
                        generationEq(generation),
                        statusEq(status)
                )
                .orderBy(alarm.createdDate.desc())
                .offset(pageable.getOffset())
                .limit(pageable.getPageSize())
                .fetch();
    }

    @Override
    public int count(Integer generation, AlarmStatus status) {
        return Math.toIntExact(queryFactory
                .select(alarm.count())
                .from(alarm)
                .where(
                        alarm.noticeId.isNull(),
                        generationEq(generation),
                        statusEq(status)
                )
                .fetchFirst());
    }

    @Override
    public Map<Long, NoticeReminderSummary> findReminderSummaries(Collection<Long> noticeIds) {
        if (noticeIds.isEmpty()) {
            return Map.of();
        }
        return queryFactory
                .select(alarm.noticeId, alarm.count(), alarm.intendedAt.max())
                .from(alarm)
                .where(alarm.noticeId.in(noticeIds), alarm.isReminder.isTrue())
                .groupBy(alarm.noticeId)
                .fetch()
                .stream()
                .collect(Collectors.toMap(
                        tuple -> tuple.get(alarm.noticeId),
                        tuple -> new NoticeReminderSummary(
                                tuple.get(alarm.count()), tuple.get(alarm.intendedAt.max()))));
    }

    private BooleanExpression generationEq(Integer generation) {
        return nonNull(generation) ? alarm.target.generation.eq(generation) : null;
    }

    private BooleanExpression statusEq(AlarmStatus status) {
        return nonNull(status) ? alarm.status.eq(status) : null;
    }
}
