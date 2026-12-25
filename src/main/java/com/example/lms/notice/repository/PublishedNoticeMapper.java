package com.example.lms.notice.repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.example.lms.notice.repository.dto.PublishedNoticeEntity;
import com.example.lms.notice.repository.dto.PublishedNoticeQueryCriteria;


/**
 * 게시된 공지 매퍼. 사용자가 조회할 수 있는 현재 게시 중인 공지의 조회와 읽음 기록(notice_read)을 다룬다.
 * SQL은 resources/mapper/notice/PublishedNoticeMapper.xml에 있다. 공지의 작성과 관리는 {@link NoticeMapper}가 맡는다.
 *
 * <p>읽음 기록은 누가 무엇을 읽었는지만 남기며 객체로 조회하지 않으므로 엔티티 클래스를 두지 않는다.
 */
@Mapper
public interface PublishedNoticeMapper {

    /**
     * 사용자가 조회할 수 있는 현재 게시 중인 공지 목록. 전체 공지와, 수강 중이거나 수료한 차수(ENROLLED, COMPLETED)의 공지, 운영자나 강사로
     * 담당하는 차수의 공지만 조회된다.
     */
    List<PublishedNoticeEntity> selectList(PublishedNoticeQueryCriteria criteria);

    /** 같은 조건의 전체 건수. 페이지와 정렬은 보지 않는다. */
    long selectCount(PublishedNoticeQueryCriteria criteria);

    /**
     * 이 공지가 이 시각에 게시 중이고 이 사용자가 조회할 수 있으면 반환한다. 공지가 없거나 조회할 수 있는 조건(상태, 기간, 대상 차수)에 맞지 않으면
     * null이다. 읽음 여부도 이 사용자 기준이다.
     */
    PublishedNoticeEntity selectVisible(@Param("noticeId") UUID noticeId, @Param("userId") UUID userId,
            @Param("now") Instant now);

    /**
     * 읽음 기록을 남긴다. 이미 읽은 공지면 넣지 않는다.
     *
     * @return 넣은 행의 수. 이미 읽은 공지면 0이다
     */
    int insertRead(@Param("id") UUID id, @Param("noticeId") UUID noticeId, @Param("userId") UUID userId,
            @Param("readAt") Instant readAt);
}
