package org.sopt.makers.operation.alarm.domain;

import jakarta.persistence.*;

import lombok.Builder;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

import org.sopt.makers.operation.schedule.converter.StringListConverter;

import java.util.ArrayList;
import java.util.List;

import static lombok.AccessLevel.PRIVATE;
import static lombok.AccessLevel.PROTECTED;

@Getter
@Builder(access = PRIVATE)
@NoArgsConstructor(access = PROTECTED)
@AllArgsConstructor(access = PRIVATE)
@Embeddable
public class AlarmTarget {

    @Column(name = "action", nullable = false, updatable = false)
    @Enumerated(EnumType.STRING)
    private AlarmSendAction sendAction;

    @Column(name = "part", nullable = false, updatable = false)
    @Enumerated(EnumType.STRING)
    private AlarmTargetPart targetPart;

    @Column(name = "target_type", nullable = false, updatable = false)
    @Enumerated(EnumType.STRING)
    private AlarmTargetType targetType;

    @Column(name = "generation", updatable = false)
    private Integer generation; // 해당 알림을 발송하는 기수

    @Setter
    @Column(name = "targets", columnDefinition = "TEXT", updatable = false)
    @Convert(converter = StringListConverter.class)
    private List<String> targetIds;

    public static AlarmTarget all(int generation) {
        return AlarmTarget.builder()
                .generation(generation)
                .sendAction(AlarmSendAction.SEND_ALL)
                .targetType(AlarmTargetType.ALL)
                .targetPart(AlarmTargetPart.ALL)
                .build();
    }

    public static AlarmTarget partialForAll(int generation, AlarmTargetPart targetPart, List<String> targetIds) {
        return AlarmTarget.builder()
                .generation(generation)
                .sendAction(AlarmSendAction.SEND)
                .targetType(AlarmTargetType.ALL)
                .targetPart(targetPart)
                .targetIds(targetIds)
                .build();
    }

    public static AlarmTarget partialForActive(int generation, AlarmTargetPart targetPart, List<String> targetIds) {
        return AlarmTarget.builder()
                .sendAction(AlarmSendAction.SEND)
                .targetType(AlarmTargetType.ACTIVE)
                .generation(generation)
                .targetPart(targetPart)
                .targetIds(targetIds)
                .build();
    }


    public static AlarmTarget partialForCsv(int generation, List<String> targetIds) {
        return AlarmTarget.builder()
                .generation(generation)
                .sendAction(AlarmSendAction.SEND)
                .targetType(AlarmTargetType.CSV)
                .targetPart(AlarmTargetPart.UNDEFINED)
                .targetIds(targetIds)
                .build();
    }

    /** 다른 발송(리마인드)에 쓸 사본. 임베디드 값을 두 엔티티가 함께 쥐지 않게 목록까지 복사한다. */
    public static AlarmTarget copyOf(AlarmTarget source) {
        return AlarmTarget.builder()
                .generation(source.generation)
                .sendAction(source.sendAction)
                .targetType(source.targetType)
                .targetPart(source.targetPart)
                .targetIds(source.targetIds == null ? null : new ArrayList<>(source.targetIds))
                .build();
    }

    /**
     * 이 발송을 받은 사용자인지 확인한다.
     * 전체 발송(ALL)은 파트와 관계없이 push가 sendAll로 앱 사용자 전원에게 보낸다.
     * targets에는 operation member만 들어가므로, ALL이면 targets를 보지 않는다.
     */
    public boolean includes(String userId) {
        if (AlarmTargetType.ALL.equals(this.targetType)) {
            return true;
        }
        return targetIds != null && targetIds.contains(userId);
    }

}
