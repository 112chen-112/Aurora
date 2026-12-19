package com.quanxiaoha.xiaohahsu.kv.biz.repository;

import com.quanxiaoha.xiaohahsu.kv.biz.domain.dataobject.CommentContentDO;
import com.quanxiaoha.xiaohahsu.kv.biz.domain.dataobject.CommentContentPrimaryKey;
import org.springframework.data.cassandra.repository.CassandraRepository;

import java.util.List;
import java.util.UUID;

public interface CommentContentRepository extends CassandraRepository<CommentContentDO, CommentContentPrimaryKey> {

    List<CommentContentDO> findByPrimaryKeyNoteIdAndPrimaryKeyYearMonthAndPrimaryKeyContentIdIn(
            Long noteId, String yearMonth, List<UUID> contentIds
    );
}
