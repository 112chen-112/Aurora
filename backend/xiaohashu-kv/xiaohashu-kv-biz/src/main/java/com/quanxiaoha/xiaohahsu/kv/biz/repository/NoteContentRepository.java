package com.quanxiaoha.xiaohahsu.kv.biz.repository;

import com.quanxiaoha.xiaohahsu.kv.biz.domain.dataobject.NoteContentDO;
import org.springframework.data.cassandra.repository.CassandraRepository;

import java.util.UUID;

public interface NoteContentRepository extends CassandraRepository<NoteContentDO, UUID> {
}
