package com.quanxiaoha.xiaohahsu.kv.biz.repository;

import com.quanxiaoha.xiaohahsu.kv.biz.domain.dataobject.CommentContentDO;
import org.springframework.data.cassandra.repository.CassandraRepository;

import java.util.List;
import java.util.UUID;

public interface CommentContentRepository extends CassandraRepository<CommentContentDO, UUID> {

    List<CommentContentDO> findByPrimaryKeyNoteIdAndPrimaryKeyYearMonthAndPrimaryKeyContentIdIn(
            Long noteId,List<String> yearMonths,List<UUID> contentIds
    );
}
