package org.sopt.makers.operation.app.notice.service;

import org.sopt.makers.operation.app.notice.dto.response.AppNoticeGetResponse;

public interface AppNoticeService {

    AppNoticeGetResponse getNotice(long userId, long noticeId);
}
