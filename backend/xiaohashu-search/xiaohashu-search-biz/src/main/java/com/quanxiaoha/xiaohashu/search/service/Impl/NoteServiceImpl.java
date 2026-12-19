package com.quanxiaoha.xiaohashu.search.service.Impl;

import cn.hutool.core.collection.CollUtil;
import com.google.common.collect.Lists;
import com.quanxiaoha.framework.common.constants.DateConstants;
import com.quanxiaoha.framework.common.response.PageResponse;
import com.quanxiaoha.framework.common.response.Response;
import com.quanxiaoha.framework.common.util.DateUtil;
import com.quanxiaoha.framework.common.util.NumberUtil;
import com.quanxiaoha.xiaohashu.search.Index.NoteIndex;
import com.quanxiaoha.xiaohashu.search.domain.mapper.SelectMapper;
import com.quanxiaoha.xiaohashu.search.dto.RebuildNoteDocumentReqDTO;
import com.quanxiaoha.xiaohashu.search.enums.NotePublishTimeRangeEnum;
import com.quanxiaoha.xiaohashu.search.enums.NoteSortTypeEnum;
import com.quanxiaoha.xiaohashu.search.model.vo.SearchNoteReqVO;
import com.quanxiaoha.xiaohashu.search.model.vo.SearchNoteRspVO;
import com.quanxiaoha.xiaohashu.search.service.NoteService;
import io.micrometer.common.util.StringUtils;
import lombok.extern.slf4j.Slf4j;
import org.elasticsearch.action.index.IndexRequest;
import org.elasticsearch.action.search.SearchRequest;
import org.elasticsearch.action.search.SearchResponse;
import org.elasticsearch.client.RequestOptions;
import org.elasticsearch.client.RestHighLevelClient;
import org.elasticsearch.common.lucene.search.function.CombineFunction;
import org.elasticsearch.common.lucene.search.function.FieldValueFactorFunction;
import org.elasticsearch.common.lucene.search.function.FunctionScoreQuery;
import org.elasticsearch.index.query.BoolQueryBuilder;

import org.elasticsearch.index.query.QueryBuilders;
import org.elasticsearch.index.query.functionscore.FieldValueFactorFunctionBuilder;
import org.elasticsearch.index.query.functionscore.FunctionScoreQueryBuilder;
import org.elasticsearch.search.SearchHit;
import org.elasticsearch.search.SearchHits;
import org.elasticsearch.search.builder.SearchSourceBuilder;
import org.elasticsearch.search.fetch.subphase.highlight.HighlightBuilder;
import org.elasticsearch.search.sort.FieldSortBuilder;
import org.elasticsearch.search.sort.SortOrder;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Slf4j
@Service
public class NoteServiceImpl implements NoteService {

    private final RestHighLevelClient restHighLevelClient;
    private final SelectMapper selectMapper;

    public NoteServiceImpl(RestHighLevelClient restHighLevelClient, SelectMapper selectMapper) {
        this.restHighLevelClient = restHighLevelClient;
        this.selectMapper = selectMapper;
    }

    @Override
    public PageResponse<SearchNoteRspVO> searchNote(SearchNoteReqVO searchNoteReqVO) {
        String keyword = searchNoteReqVO.getKeyword();
        Integer pageNo = searchNoteReqVO.getPageNo();

        //开始拼接es请求体
        SearchRequest searchRequest = new SearchRequest(NoteIndex.NAME);
        SearchSourceBuilder sourceBuilder = new SearchSourceBuilder();

        //match:关键词匹配条件，相当于 where and
        BoolQueryBuilder boolQueryBuilder = QueryBuilders.boolQuery().must(
            QueryBuilders.multiMatchQuery(keyword).field(NoteIndex.FIELD_NOTE_TITLE,2.0f).field(NoteIndex.FIELD_NOTE_TOPIC)

        );

        //类型筛选
        Integer type = searchNoteReqVO.getType();
        if(Objects.nonNull(type))
        {
            boolQueryBuilder.filter(QueryBuilders.termQuery(NoteIndex.FIELD_NOTE_TYPE,type));
        }

        Integer publishTimeRange = searchNoteReqVO.getPublishTimeRange();
        NotePublishTimeRangeEnum notePublishTimeRangeEnum = NotePublishTimeRangeEnum.valueOf(publishTimeRange);

        if(Objects.nonNull(notePublishTimeRangeEnum))
        {
            String endTime = LocalDateTime.now().format(DateConstants.DATE_FORMAT_Y_M_D_H_M_S);
            String startTime = null;
            switch (notePublishTimeRangeEnum) {
                case DAY -> startTime = DateUtil.localDateTime2String(LocalDateTime.now().minusDays(1));
                case WEEK -> startTime = DateUtil.localDateTime2String(LocalDateTime.now().minusDays(7));
                case HALF_YEAR -> startTime = DateUtil.localDateTime2String(LocalDateTime.now().minusMonths(6));
            }
            if(StringUtils.isNotBlank(startTime))
            {
                boolQueryBuilder.filter(QueryBuilders.rangeQuery(NoteIndex.FIELD_NOTE_CREATE_TIME).gte(startTime).lte(endTime));
            }


        }



        //如果有指定排序规则则按照规则排序，没有则则综合评分排序
        NoteSortTypeEnum typeEnum = NoteSortTypeEnum.valueOf(searchNoteReqVO.getSort());
        if(Objects.nonNull(typeEnum))
        {
            sourceBuilder.query(boolQueryBuilder);
            switch (typeEnum) {
                case LATEST -> sourceBuilder.sort(new FieldSortBuilder(NoteIndex.FIELD_NOTE_CREATE_TIME).order(SortOrder.DESC));
                case MOST_LIKE -> sourceBuilder.sort(new FieldSortBuilder(NoteIndex.FIELD_NOTE_LIKE_TOTAL).order(SortOrder.DESC));
                case MOST_COLLECT -> sourceBuilder.sort(new FieldSortBuilder(NoteIndex.FIELD_NOTE_COLLECT_TOTAL).order(SortOrder.DESC));
                case MOST_COMMENT -> sourceBuilder.sort(new FieldSortBuilder(NoteIndex.FIELD_NOTE_COMMENT_TOTAL).order(SortOrder.DESC));

            }
        }
        else
        {
            // 设置排序
            // "sort": [
            //     {
            //       "_score": {
            //         "order": "desc"
            //       }
            //     }
            //   ]

            sourceBuilder.sort(new FieldSortBuilder("_score").order(SortOrder.DESC));
            FunctionScoreQueryBuilder.FilterFunctionBuilder[] filterFunctionBuilders
                    = new FunctionScoreQueryBuilder.FilterFunctionBuilder[]
                    {
                            new FunctionScoreQueryBuilder.FilterFunctionBuilder(
                                    new FieldValueFactorFunctionBuilder(NoteIndex.FIELD_NOTE_LIKE_TOTAL)
                                            .factor(0.5f)
                                            .modifier(FieldValueFactorFunction.Modifier.SQRT)
                                            .missing(0)
                            ),
                            new FunctionScoreQueryBuilder.FilterFunctionBuilder(
                                    new FieldValueFactorFunctionBuilder(NoteIndex.FIELD_NOTE_COLLECT_TOTAL)
                                            .factor(0.3f)
                                            .missing(0)
                                            .modifier(FieldValueFactorFunction.Modifier.SQRT)
                            ),
                            new FunctionScoreQueryBuilder.FilterFunctionBuilder(
                                    new FieldValueFactorFunctionBuilder(NoteIndex.FIELD_NOTE_COMMENT_TOTAL)
                                            .factor(0.2f)
                                            .missing(0)
                                            .modifier(FieldValueFactorFunction.Modifier.SQRT)
                            )

                    };

            FunctionScoreQueryBuilder functionScoreQueryBuilder
                    = new FunctionScoreQueryBuilder(boolQueryBuilder,filterFunctionBuilders)
                    .scoreMode(FunctionScoreQuery.ScoreMode.SUM)
                    .boostMode(CombineFunction.SUM);
            sourceBuilder.query(functionScoreQueryBuilder);
        }
        // 创建 FilterFunctionBuilder 数组
        // "functions": [
        //         {
        //           "field_value_factor": {
        //             "field": "like_total",
        //             "factor": 0.5,
        //             "modifier": "sqrt",
        //             "missing": 0
        //           }
        //         },
        //         {
        //           "field_value_factor": {
        //             "field": "collect_total",
        //             "factor": 0.3,
        //             "modifier": "sqrt",
        //             "missing": 0
        //           }
        //         },
        //         {
        //           "field_value_factor": {
        //             "field": "comment_total",
        //             "factor": 0.2,
        //             "modifier": "sqrt",
        //             "missing": 0
        //           }
        //         }
        //       ],

        //分页
        int pageSize = 10;
        int from = (pageNo-1)*pageSize;
        sourceBuilder.from(from);
        sourceBuilder.size(pageSize);
        //高亮
        HighlightBuilder highlightBuilder = new HighlightBuilder();
        highlightBuilder.field(NoteIndex.FIELD_NOTE_TITLE).preTags("<strong>").postTags("</strong>");
        sourceBuilder.highlighter(highlightBuilder);

        searchRequest.source(sourceBuilder);

        //查询并返回
        List<SearchNoteRspVO> searchNoteRspVOS = null;
        long total = 0;
        try{
            log.info("==> SearchRequest: {}", searchRequest.source().toString());

            SearchResponse response = restHighLevelClient.search(searchRequest, RequestOptions.DEFAULT);
            total = response.getHits().getTotalHits().value;
            log.info("==> 命中文档总数, hits: {}", total);
            searchNoteRspVOS = Lists.newArrayList();
            SearchHits hits = response.getHits();
            for (SearchHit hit : hits) {
                log.info("==> 文档数据: {}", hit.getSourceAsString());
                Map<String,Object> sourceMap = hit.getSourceAsMap();

                //提取特定字段
                Long noteId = ((Number)sourceMap.get(NoteIndex.FIELD_NOTE_ID)).longValue();
                String cover = (String) sourceMap.get(NoteIndex.FIELD_NOTE_COVER);
                String title = (String) sourceMap.get(NoteIndex.FIELD_NOTE_TITLE);
                String avatar = (String) sourceMap.get(NoteIndex.FIELD_NOTE_AVATAR);
                String nickname = (String)sourceMap.get(NoteIndex.FIELD_NOTE_NICKNAME);
                String updateTimeStr = (String) sourceMap.get(NoteIndex.FIELD_NOTE_UPDATE_TIME);
                LocalDateTime updateTime = LocalDateTime.parse(updateTimeStr, DateConstants.DATE_FORMAT_Y_M_D_H_M_S);
                Integer likeTotal = (Integer) sourceMap.get(NoteIndex.FIELD_NOTE_LIKE_TOTAL);
                Integer commentTotal = (Integer) sourceMap.get(NoteIndex.FIELD_NOTE_COMMENT_TOTAL);
                Integer collectTotal = (Integer) sourceMap.get(NoteIndex.FIELD_NOTE_COLLECT_TOTAL);
                String highLightTitle = null;
                if(CollUtil.isNotEmpty(hit.getHighlightFields())&&hit.getHighlightFields().containsKey(NoteIndex.FIELD_NOTE_TITLE)){
                    highLightTitle = hit.getHighlightFields().get(NoteIndex.FIELD_NOTE_TITLE).getFragments()[0].string();
                }
                SearchNoteRspVO searchNoteRspVO = SearchNoteRspVO.builder()
                        .noteId(noteId)
                        .creatorId(sourceMap.get("creator_id") == null ? null : sourceMap.get("creator_id").toString())
                        .videoUri((String) sourceMap.get("video_uri"))
                        .type(((Number) sourceMap.getOrDefault("type", 0)).intValue())
                        .cover(cover)
                        .title(title)
                        .highlightTitle(highLightTitle)
                        .avatar(avatar)
                        .nickname(nickname)
                        .updateTime(DateUtil.formatRelativeTime(updateTime))
                        // 省略...
                        .commentTotal(NumberUtil.formatNumberString(commentTotal))
                        .collectTotal(NumberUtil.formatNumberString(collectTotal))
                        .likeTotal(NumberUtil.formatNumberString(likeTotal))
                        .build();
                searchNoteRspVOS.add(searchNoteRspVO);
            }

        } catch (Exception e)
        {
            log.error("==> 查询 Elasticsearch 异常: ", e);
        }

        return PageResponse.success(searchNoteRspVOS,pageNo,total);
    }

    @Override
    public Response<Long> rebuildDocument(RebuildNoteDocumentReqDTO rebuildNoteDocumentReqDTO) {
        Long noteId = rebuildNoteDocumentReqDTO.getId();

        List<Map<String,Object>> r = selectMapper.selectEsNoteIndexData(noteId,null);
        for (Map<String, Object> recordMap : r) {
            IndexRequest ir = new IndexRequest(NoteIndex.NAME);

            ir.id(String.valueOf(recordMap.get(NoteIndex.FIELD_NOTE_ID)));
            ir.source(recordMap);

            try {
                restHighLevelClient.index(ir,RequestOptions.DEFAULT);
            } catch (IOException e) {
                log.error("==>重建笔记文档失败",e);
            }
        }
        return Response.success();
    }
}
