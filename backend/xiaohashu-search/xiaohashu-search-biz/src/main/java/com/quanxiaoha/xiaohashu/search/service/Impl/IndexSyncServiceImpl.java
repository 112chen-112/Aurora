package com.quanxiaoha.xiaohashu.search.service.Impl;

import cn.hutool.core.collection.CollUtil;
import com.quanxiaoha.xiaohashu.search.Index.NoteIndex;
import com.quanxiaoha.xiaohashu.search.Index.UserIndex;
import com.quanxiaoha.xiaohashu.search.domain.mapper.SelectMapper;
import com.quanxiaoha.xiaohashu.search.service.IndexSyncService;
import lombok.extern.slf4j.Slf4j;
import org.elasticsearch.action.bulk.BulkRequest;
import org.elasticsearch.action.index.IndexRequest;
import org.elasticsearch.client.RequestOptions;
import org.elasticsearch.client.RestHighLevelClient;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.List;
import java.util.Map;

@Service
@Slf4j
public class IndexSyncServiceImpl implements IndexSyncService {

    private final SelectMapper selectMapper;
    private final RestHighLevelClient restHighLevelClient;

    public IndexSyncServiceImpl(SelectMapper selectMapper, RestHighLevelClient restHighLevelClient) {
        this.selectMapper = selectMapper;
        this.restHighLevelClient = restHighLevelClient;
    }

    @Override
    public void syncNoteIndex(Long noteId) throws IOException {
        if (noteId == null) {
            return;
        }
        syncNoteIndexBatch(List.of(noteId));
    }

    @Override
    public void syncNoteIndexBatch(List<Long> noteIds) throws IOException {
        if (CollUtil.isEmpty(noteIds)) {
            return;
        }

        List<Long> distinctNoteIds = noteIds.stream()
                .filter(id -> id != null && id > 0)
                .distinct()
                .toList();
        if (CollUtil.isEmpty(distinctNoteIds)) {
            return;
        }

        List<Map<String, Object>> records = selectMapper.selectEsNoteIndexDataByNoteIds(distinctNoteIds);
        BulkRequest bulkRequest = new BulkRequest();
        for (Map<String, Object> record : records) {
            IndexRequest indexRequest = new IndexRequest(NoteIndex.NAME);
            indexRequest.id(String.valueOf(record.get(NoteIndex.FIELD_NOTE_ID)));
            indexRequest.source(record);
            bulkRequest.add(indexRequest);
        }

        if (bulkRequest.numberOfActions() == 0) {
            return;
        }

        restHighLevelClient.bulk(bulkRequest, RequestOptions.DEFAULT);
        log.info("==> 【搜索服务：笔记索引批量刷新】完成, noteIds: {}", distinctNoteIds);
    }

    @Override
    public void syncUserIndex(Long userId) throws IOException {
        if (userId == null) {
            return;
        }
        syncUserIndexBatch(List.of(userId));
    }

    @Override
    public void syncUserIndexBatch(List<Long> userIds) throws IOException {
        if (CollUtil.isEmpty(userIds)) {
            return;
        }

        List<Long> distinctUserIds = userIds.stream()
                .filter(id -> id != null && id > 0)
                .distinct()
                .toList();
        if (CollUtil.isEmpty(distinctUserIds)) {
            return;
        }

        List<Map<String, Object>> records = selectMapper.selectEsUserIndexDataByUserIds(distinctUserIds);
        BulkRequest bulkRequest = new BulkRequest();
        for (Map<String, Object> record : records) {
            IndexRequest indexRequest = new IndexRequest(UserIndex.NAME);
            indexRequest.id(String.valueOf(record.get(UserIndex.FIELD_USER_ID)));
            indexRequest.source(record);
            bulkRequest.add(indexRequest);
        }

        if (bulkRequest.numberOfActions() == 0) {
            return;
        }

        restHighLevelClient.bulk(bulkRequest, RequestOptions.DEFAULT);
        log.info("==> 【搜索服务：用户索引批量刷新】完成, userIds: {}", distinctUserIds);
    }
}
