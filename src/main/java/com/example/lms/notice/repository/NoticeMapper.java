package com.example.lms.notice.repository;

import java.util.List;
import java.util.UUID;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.example.lms.common.paging.PageQuery;
import com.example.lms.notice.repository.dto.NoticeEntity;
import com.example.lms.notice.repository.dto.NoticeHistoryEntity;
import com.example.lms.notice.repository.dto.NoticeQueryCriteria;
import com.example.lms.notice.repository.dto.NoticeStatus;

/**
 * 공지 관리 매퍼. 모든 상태의 공지와 그 변경 이력을 다룬다. SQL은 resources/mapper/notice/NoticeMapper.xml에 있다.
 * 현재 게시 중인 공지의 조회와 읽음 기록은 {@link PublishedNoticeMapper}가 맡는다.
 */
@Mapper
public interface NoticeMapper {

    int insert(NoticeEntity notice);

    int update(@Param("notice") NoticeEntity notice, @Param("expectedStatus") NoticeStatus expectedStatus);

    int delete(@Param("id") UUID id, @Param("expectedStatus") NoticeStatus expectedStatus);

    NoticeEntity selectById(@Param("id") UUID id);

    List<NoticeEntity> selectList(NoticeQueryCriteria criteria);

    long selectCount(NoticeQueryCriteria criteria);

    int deleteReadsByNoticeId(@Param("noticeId") UUID noticeId);

    // ---------- 변경 이력 ----------
    int insertHistory(NoticeHistoryEntity history);

    List<NoticeHistoryEntity> selectHistoriesByNoticeId(@Param("noticeId") UUID noticeId,
                                                        @Param("page") PageQuery<Void> page);

    long selectHistoryCountByNoticeId(@Param("noticeId") UUID noticeId);

    int deleteHistoriesByNoticeId(@Param("noticeId") UUID noticeId);
}
