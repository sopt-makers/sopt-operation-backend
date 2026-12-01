package org.sopt.makers.operation.web.notice.service;

import org.sopt.makers.operation.alarm.domain.AlarmStatus;
import org.sopt.makers.operation.web.notice.dto.request.NoticeCreateRequest;
import org.sopt.makers.operation.web.notice.dto.request.NoticeImageUploadUrlRequest;
import org.sopt.makers.operation.web.notice.dto.request.NoticeUpdateRequest;
import org.sopt.makers.operation.web.notice.dto.response.NoticeCreateResponse;
import org.sopt.makers.operation.web.notice.dto.response.NoticeGetResponse;
import org.sopt.makers.operation.web.notice.dto.response.NoticeImageUploadUrlResponse;
import org.sopt.makers.operation.web.notice.dto.response.NoticeListGetResponse;
import org.springframework.data.domain.Pageable;

public interface NoticeService {

    NoticeImageUploadUrlResponse createImageUploadUrls(NoticeImageUploadUrlRequest request);

    NoticeCreateResponse createNotice(NoticeCreateRequest request);

    NoticeGetResponse getNotice(long noticeId);

    NoticeListGetResponse getNotices(Integer generation, AlarmStatus status, Pageable pageable);

    void updateNotice(long noticeId, NoticeUpdateRequest request);

    void deleteNotice(long noticeId);
}
