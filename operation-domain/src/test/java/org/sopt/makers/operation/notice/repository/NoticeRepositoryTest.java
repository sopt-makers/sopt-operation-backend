package org.sopt.makers.operation.notice.repository;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.sopt.makers.operation.alarm.domain.Alarm;
import org.sopt.makers.operation.alarm.domain.AlarmCategory;
import org.sopt.makers.operation.alarm.domain.AlarmContent;
import org.sopt.makers.operation.alarm.domain.AlarmLinkType;
import org.sopt.makers.operation.alarm.domain.AlarmStatus;
import org.sopt.makers.operation.alarm.domain.AlarmTarget;
import org.sopt.makers.operation.alarm.repository.AlarmRepository;
import org.sopt.makers.operation.common.config.JpaAuditingConfig;
import org.sopt.makers.operation.common.config.JpaQueryFactoryConfig;
import org.sopt.makers.operation.config.ValueConfig;
import org.sopt.makers.operation.notice.domain.Notice;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;

@DataJpaTest
@Import({JpaQueryFactoryConfig.class, JpaAuditingConfig.class})
class NoticeRepositoryTest {

    private static final AlarmContent PUSH = AlarmContent.withoutLink("제목", "본문", AlarmCategory.NOTICE);

    @Autowired
    private NoticeRepository noticeRepository;

    @Autowired
    private AlarmRepository alarmRepository;

    @Autowired
    private EntityManager entityManager;

    /** 기존 AttendanceRepositoryImpl이 주입받는다. 이 테스트에서는 쓰지 않는다. */
    @MockBean
    private ValueConfig valueConfig;

    @Test
    void 공지와_이미지를_저장하고_표시_순서대로_읽는다() {
        Notice saved = noticeRepository.save(Notice.create(
                "제목", "본문", AlarmLinkType.NONE, null, List.of("https://b/notice-images/2.png", "https://b/notice-images/1.png")));
        flushAndClear();

        Notice found = noticeRepository.findByIdAndDeletedAtIsNull(saved.getId()).orElseThrow();

        assertThat(found.getImageUrls())
                .containsExactly("https://b/notice-images/2.png", "https://b/notice-images/1.png");
        assertThat(found.getCreatedAt()).isNotNull();
        assertThat(found.getUpdatedAt()).isNotNull();
    }

    @Test
    void 이미지를_바꾸면_빠진_행은_지워진다() {
        Notice saved = noticeRepository.save(Notice.create(
                "제목", "본문", AlarmLinkType.NONE, null, List.of("https://b/notice-images/a.png", "https://b/notice-images/b.png")));
        flushAndClear();

        Notice found = noticeRepository.findById(saved.getId()).orElseThrow();
        found.update("제목", "본문", AlarmLinkType.NONE, null, List.of("https://b/notice-images/b.png"));
        flushAndClear();

        assertThat(imageRows(saved.getId())).containsExactly(tupleOf(1, "https://b/notice-images/b.png"));
    }

    @Test
    void 이미지_순서를_바꾸고_늘리면_표시_순서가_1부터_다시_저장된다() {
        Notice saved = noticeRepository.save(Notice.create(
                "제목", "본문", AlarmLinkType.NONE, null, List.of("https://b/notice-images/a.png", "https://b/notice-images/b.png")));
        flushAndClear();

        Notice found = noticeRepository.findById(saved.getId()).orElseThrow();
        found.update("제목", "본문", AlarmLinkType.NONE, null, List.of(
                "https://b/notice-images/c.png", "https://b/notice-images/a.png", "https://b/notice-images/d.png"));
        flushAndClear();

        assertThat(imageRows(saved.getId())).containsExactly(
                tupleOf(1, "https://b/notice-images/c.png"),
                tupleOf(2, "https://b/notice-images/a.png"),
                tupleOf(3, "https://b/notice-images/d.png"));
        assertThat(noticeRepository.findById(saved.getId()).orElseThrow().getImageUrls()).containsExactly(
                "https://b/notice-images/c.png", "https://b/notice-images/a.png", "https://b/notice-images/d.png");
    }

    @Test
    void 삭제한_공지는_조회되지_않는다() {
        Notice notice = Notice.create("제목", "본문", AlarmLinkType.NONE, null, List.of());
        notice.delete(LocalDateTime.now());
        Notice saved = noticeRepository.save(notice);
        flushAndClear();

        assertThat(noticeRepository.findByIdAndDeletedAtIsNull(saved.getId())).isEmpty();
    }

    @Test
    void 목록은_삭제되지_않은_공지만_발송_상태로_걸러_최신순으로_준다() {
        Notice sent = saveNoticeWithAlarm("발송 완료", Alarm.instant(AlarmTarget.all(36), PUSH));
        Notice reserved = saveNoticeWithAlarm(
                "발송 예약", Alarm.scheduled(AlarmTarget.all(36), PUSH, LocalDateTime.now().plusDays(1)));
        Notice deleted = saveNoticeWithAlarm("삭제됨", Alarm.instant(AlarmTarget.all(36), PUSH));
        deleted.delete(LocalDateTime.now());
        alarmRepository.save(Alarm.instant(AlarmTarget.all(36), PUSH)); // 일반 알림
        flushAndClear();

        LocalDateTime now = LocalDateTime.now();
        List<NoticeWithAlarm> all = noticeRepository.findOrderByCreatedAt(null, null, now, PageRequest.of(0, 10));
        List<NoticeWithAlarm> scheduled =
                noticeRepository.findOrderByCreatedAt(null, AlarmStatus.SCHEDULED, now, PageRequest.of(0, 10));

        assertThat(all).extracting(row -> row.notice().getId()).containsExactly(reserved.getId(), sent.getId());
        assertThat(noticeRepository.count(null, null, now)).isEqualTo(2);
        assertThat(scheduled).extracting(row -> row.notice().getId()).containsExactly(reserved.getId());
        assertThat(noticeRepository.count(null, AlarmStatus.SCHEDULED, now)).isEqualTo(1);
    }

    @Test
    void 예약_시각이_지난_예약은_상태_콜백이_없어도_발송_완료로_분류한다() {
        LocalDateTime intendedAt = LocalDateTime.now().plusHours(1);
        Notice overdue = saveNoticeWithAlarm("콜백 없음", Alarm.scheduled(AlarmTarget.all(36), PUSH, intendedAt));
        flushAndClear();
        LocalDateTime afterSend = intendedAt.plusMinutes(5);

        List<NoticeWithAlarm> completed =
                noticeRepository.findOrderByCreatedAt(null, AlarmStatus.COMPLETED, afterSend, PageRequest.of(0, 10));
        List<NoticeWithAlarm> scheduled =
                noticeRepository.findOrderByCreatedAt(null, AlarmStatus.SCHEDULED, afterSend, PageRequest.of(0, 10));

        assertThat(completed).extracting(row -> row.notice().getId()).containsExactly(overdue.getId());
        assertThat(scheduled).isEmpty();
        assertThat(completed.get(0).alarm().statusAt(afterSend)).isEqualTo(AlarmStatus.COMPLETED);
    }

    @Test
    void 상태가_먼저_COMPLETED로_바뀐_예약도_예약_시각_전이면_발송_예약으로_분류한다() {
        Alarm alarm = Alarm.scheduled(AlarmTarget.all(36), PUSH, LocalDateTime.now().plusHours(1));
        alarm.updateStatusToComplete(LocalDateTime.now());
        Notice notice = saveNoticeWithAlarm("상태 먼저 바뀜", alarm);
        flushAndClear();
        LocalDateTime now = LocalDateTime.now();

        assertThat(noticeRepository.findOrderByCreatedAt(null, AlarmStatus.SCHEDULED, now, PageRequest.of(0, 10)))
                .extracting(row -> row.notice().getId()).containsExactly(notice.getId());
        assertThat(noticeRepository.count(null, AlarmStatus.COMPLETED, now)).isZero();
    }

    @Test
    void 일반_알림_목록에는_공지_발송이_빠진다() {
        saveNoticeWithAlarm("공지", Alarm.instant(AlarmTarget.all(36), PUSH));
        Alarm general = alarmRepository.save(Alarm.instant(AlarmTarget.all(36), PUSH));
        flushAndClear();

        List<Alarm> alarms = alarmRepository.findOrderByCreatedDate(null, null, PageRequest.of(0, 10));

        assertThat(alarms).extracting(Alarm::getId).containsExactly(general.getId());
        assertThat(alarmRepository.count(null, null)).isEqualTo(1);
    }

    @Test
    void 공지_ID로_발송_정보를_찾는다() {
        Notice notice = saveNoticeWithAlarm("공지", Alarm.instant(AlarmTarget.all(36), PUSH));
        flushAndClear();

        assertThat(alarmRepository.findByNoticeId(notice.getId()))
                .get()
                .extracting(Alarm::getNoticeId)
                .isEqualTo(notice.getId());
    }

    private Notice saveNoticeWithAlarm(String title, Alarm alarm) {
        Notice notice = noticeRepository.save(Notice.create(title, "본문", AlarmLinkType.NONE, null, List.of()));
        alarm.linkNotice(notice.getId());
        alarmRepository.save(alarm);
        entityManager.flush();
        return notice;
    }

    /** notice_images 행을 (display_order, url)로 읽는다. 엔티티를 거치지 않고 저장된 값을 본다. */
    @SuppressWarnings("unchecked")
    private List<String> imageRows(long noticeId) {
        List<Object[]> rows = entityManager.createNativeQuery(
                        "select display_order, url from notice_images where notice_id = :id order by display_order")
                .setParameter("id", noticeId)
                .getResultList();
        return rows.stream().map(row -> tupleOf(((Number) row[0]).intValue(), (String) row[1])).toList();
    }

    private static String tupleOf(int displayOrder, String url) {
        return displayOrder + ":" + url;
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }
}
