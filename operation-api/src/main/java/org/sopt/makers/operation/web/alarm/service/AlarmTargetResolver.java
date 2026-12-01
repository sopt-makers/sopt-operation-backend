package org.sopt.makers.operation.web.alarm.service;

import static org.sopt.makers.operation.code.failure.AlarmFailureCode.INVALID_ALARM_TARGET_TYPE;

import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.sopt.makers.operation.alarm.domain.AlarmTarget;
import org.sopt.makers.operation.alarm.domain.AlarmTargetType;
import org.sopt.makers.operation.config.ValueConfig;
import org.sopt.makers.operation.exception.AlarmException;
import org.sopt.makers.operation.member.domain.Member;
import org.sopt.makers.operation.member.repository.MemberRepository;
import org.springframework.stereotype.Component;

/**
 * 발송 대상을 사용자 ID 목록으로 푼다. 결과는 alarms.targets에 저장되고,
 * 공지 상세의 수신자 확인({@link AlarmTarget#includes})이 이 값을 쓴다.
 */
@Component
@RequiredArgsConstructor
public class AlarmTargetResolver {

    private final MemberRepository memberRepository;
    private final ValueConfig valueConfig;

    public List<String> resolveTargetIds(AlarmTarget target) {
        AlarmTargetType targetType = target.getTargetType();
        if (targetType.equals(AlarmTargetType.CSV)) {
            return target.getTargetIds();
        }

        List<Member> members = switch (targetType) {
            case ALL -> memberRepository.findAll();
            case ACTIVE -> memberRepository.find(valueConfig.getGENERATION(), target.getTargetPart().toPartDomain());
            default -> throw new AlarmException(INVALID_ALARM_TARGET_TYPE);
        };
        return members.stream()
                .map(Member::getId)
                .filter(Objects::nonNull)
                .map(String::valueOf)
                .toList();
    }
}
