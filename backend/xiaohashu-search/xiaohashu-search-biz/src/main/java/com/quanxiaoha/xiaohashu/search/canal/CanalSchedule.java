package com.quanxiaoha.xiaohashu.search.canal;

import com.alibaba.otter.canal.client.CanalConnector;
import com.alibaba.otter.canal.protocol.CanalEntry;
import com.alibaba.otter.canal.protocol.Message;
import com.google.common.collect.Maps;
import com.quanxiaoha.xiaohashu.search.Index.NoteIndex;
import com.quanxiaoha.xiaohashu.search.Index.UserIndex;
import com.quanxiaoha.xiaohashu.search.domain.mapper.SelectMapper;
import com.quanxiaoha.xiaohashu.search.enums.NoteStatusEnum;
import com.quanxiaoha.xiaohashu.search.enums.NoteVisibleEnum;
import com.quanxiaoha.xiaohashu.search.enums.StatusEnum;
import com.quanxiaoha.xiaohashu.search.service.IndexSyncService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;

import org.elasticsearch.action.bulk.BulkRequest;
import org.elasticsearch.action.delete.DeleteRequest;
import org.elasticsearch.action.index.IndexRequest;
import org.elasticsearch.client.RequestOptions;
import org.elasticsearch.client.RestHighLevelClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Component
@Slf4j
public class CanalSchedule implements Runnable{

    @Resource
    private SelectMapper selectMapper;

    @Resource
    private CanalProperties canalProperties;
    @Resource
    private CanalConnector canalConnector;

    @Resource
    private RestHighLevelClient restHighLevelClient;
    @Resource
    private IndexSyncService indexSyncService;

    @Override
    @Scheduled(fixedDelay = 100)
    public void run() {

        long batchId = -1;
        try{
            Message message = canalConnector.getWithoutAck(canalProperties.getBatchSize());
            batchId = message.getId();
            if (batchId == -1) return;
            if (!message.getEntries().isEmpty()) processEntry(message.getEntries());
            canalConnector.ack(batchId);

        }catch (Exception e)
        {
            log.error("消费 Canal 批次数据异常", e);
            // 如果出现异常，需要进行数据回滚，以便重新消费这批次的数据
            if (batchId != -1) canalConnector.rollback(batchId);
        }

    }

    private void processEntry(List<CanalEntry.Entry> entries) throws Exception {

        for (CanalEntry.Entry e : entries) {
        //  只关注行变化
            if(e.getEntryType() == CanalEntry.EntryType.ROWDATA)
            {
                CanalEntry.EventType eventType = e.getHeader().getEventType();
                String database = e.getHeader().getSchemaName();
                String table = e.getHeader().getTableName();

                CanalEntry.RowChange rc = CanalEntry.RowChange.parseFrom(e.getStoreValue());
                for (CanalEntry.RowData rowData : rc.getRowDatasList()) {
                    List<CanalEntry.Column> columns = eventType == CanalEntry.EventType.DELETE
                            ? rowData.getBeforeColumnsList() : rowData.getAfterColumnsList();
                    Map<String,Object> columnMap = parseColumn2Map(columns);
                    //在此处理数据
                    processEvent(columnMap,table,eventType);
                    log.debug("Canal {} {}.{} id={}", eventType, database, table, columnMap.get("id"));
                }
            }
        }
    }

    private void processEvent(Map<String, Object> columnMap, String table, CanalEntry.EventType eventType) throws IOException {
        switch (table) {
            case "t_note"->handleNoteEvent(columnMap,eventType);
            case "t_user"->handleUserEvent(columnMap,eventType);
            default -> log.warn("Table: {} not support", table);
        }
    }

    private void handleNoteEvent(Map<String, Object> columnMap, CanalEntry.EventType eventType) throws IOException {

        Long noteId = Long.valueOf(columnMap.get("id").toString());

        switch (eventType) {
            case DELETE -> deleteDocument(String.valueOf(noteId));
            case INSERT -> syncNoteIndex(noteId);
            case UPDATE -> {
                //todo 记录更新事件
                Integer status = Integer.parseInt(columnMap.get("status").toString());
                Integer visible = Integer.parseInt(columnMap.get("visible").toString());

                if(Objects.equals(status, NoteStatusEnum.NORMAL.getCode())
                        &&Objects.equals(visible, NoteVisibleEnum.PUBLIC.getCode()))
                {
                    syncNoteIndex(noteId);
                } else if (Objects.equals(visible, NoteVisibleEnum.PRIVATE.getCode()) // 仅对自己可见
                        || Objects.equals(status, NoteStatusEnum.DELETED.getCode())
                        || Objects.equals(status, NoteStatusEnum.DOWNED.getCode()))
                {
                    //todo delete
                    deleteDocument(String.valueOf(noteId));
                }
            }
            default -> log.warn("Unhandled event type for t_note: {}", eventType);
        }
    }

    private void deleteDocument(String documentId) throws IOException {
        DeleteRequest deleteRequest = new DeleteRequest(NoteIndex.NAME,documentId);
        restHighLevelClient.delete(deleteRequest,RequestOptions.DEFAULT);

    }

    private void syncNoteIndex(Long noteId) throws IOException {
        indexSyncService.syncNoteIndex(noteId);

    }

    private void handleUserEvent(Map<String, Object> columnMap, CanalEntry.EventType eventType) throws IOException {

        Long userId =  Long.valueOf(columnMap.get("id").toString());
        switch (eventType) {
            case DELETE -> deleteUserDocument(String.valueOf(userId));
            case INSERT -> syncUserIndex(userId);
            case UPDATE -> {
                //普通修改的话进行用户索引全字段更新，不过要是改了昵称要将笔记索引中的昵称一并更新
                Integer status = Integer.parseInt(columnMap.get("status").toString());
                Integer isDeleted = Integer.parseInt(columnMap.get("is_deleted").toString());
                if(Objects.equals(status, StatusEnum.ENABLED.getCode())&&Objects.equals(isDeleted,0))
                {
                    // 更新用户索引、笔记索引
                    syncNotesIndexAndUserIndex(userId);
                } else if (Objects.equals(status,StatusEnum.DISABLED.getCode())||Objects.equals(isDeleted,1)) {
                    deleteUserDocument(String.valueOf(userId));
                    
                }

            }
            default -> log.warn("Unhandled event type for t_user: {}", eventType);
        }
        
    }

    private void deleteUserDocument(String documentId) throws IOException {
        DeleteRequest dr = new DeleteRequest(UserIndex.NAME,documentId);
        restHighLevelClient.delete(dr,RequestOptions.DEFAULT);
    }

    private void syncNotesIndexAndUserIndex(Long userId) throws IOException {

        BulkRequest bulkRequest = new BulkRequest();
        List<Map<String,Object>> userResult = selectMapper.selectEsUserIndexData(userId);
        for (Map<String, Object> recordMap : userResult) {
            IndexRequest ir = new IndexRequest(UserIndex.NAME);
            ir.id(recordMap.get("id").toString());
            ir.source(recordMap);
            bulkRequest.add(ir);
        }
        //同时更新note的索引
        List<Map<String, Object>> noteResult = selectMapper.selectEsNoteIndexData(null, userId);
        for (Map<String, Object> recordMap : noteResult) {
            // 创建索引请求对象，指定索引名称
            IndexRequest indexRequest = new IndexRequest(NoteIndex.NAME);
            // 设置文档的 ID，使用记录中的主键 “id” 字段值
            indexRequest.id((String.valueOf(recordMap.get(NoteIndex.FIELD_NOTE_ID))));
            // 设置文档的内容，使用查询结果的记录数据
            indexRequest.source(recordMap);
            // 将每个 IndexRequest 加入到 BulkRequest
            bulkRequest.add(indexRequest);
        }

        if (bulkRequest.numberOfActions() > 0) {
            var result = restHighLevelClient.bulk(bulkRequest, RequestOptions.DEFAULT);
            if (result.hasFailures()) throw new IOException(result.buildFailureMessage());
        }
    }

    private void syncUserIndex(Long userId) throws IOException {
        List<Map<String, Object>> r = selectMapper.selectEsUserIndexData(userId);
        for (Map<String, Object> resultMap : r) {
            IndexRequest ir = new IndexRequest(UserIndex.NAME);
            ir.id(String.valueOf(resultMap.get(UserIndex.FIELD_USER_ID)));
            ir.source(resultMap);
            restHighLevelClient.index(ir,RequestOptions.DEFAULT);
        }

    }

    private Map<String, Object> parseColumn2Map(List<CanalEntry.Column> columns) {
        Map<String,Object> map = Maps.newHashMap();
        columns.forEach(column ->{
            if(Objects.isNull(column)) return;
            map.put(column.getName(),column.getValue());
        });
        return map;
    }



}
