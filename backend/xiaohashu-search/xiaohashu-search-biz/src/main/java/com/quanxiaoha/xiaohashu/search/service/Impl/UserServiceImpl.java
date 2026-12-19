package com.quanxiaoha.xiaohashu.search.service.Impl;

import cn.hutool.core.collection.CollUtil;
import com.google.common.collect.Lists;
import com.quanxiaoha.framework.common.response.PageResponse;
import com.quanxiaoha.framework.common.response.Response;
import com.quanxiaoha.framework.common.util.NumberUtil;
import com.quanxiaoha.xiaohashu.search.Index.UserIndex;
import com.quanxiaoha.xiaohashu.search.domain.mapper.SelectMapper;
import com.quanxiaoha.xiaohashu.search.dto.RebuildUserDocumentReqDTO;
import com.quanxiaoha.xiaohashu.search.model.vo.SearchUserReqVO;
import com.quanxiaoha.xiaohashu.search.model.vo.SearchUserRspVO;
import com.quanxiaoha.xiaohashu.search.service.UserService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.elasticsearch.action.index.IndexRequest;
import org.elasticsearch.action.search.SearchRequest;
import org.elasticsearch.action.search.SearchResponse;
import org.elasticsearch.client.RequestOptions;
import org.elasticsearch.client.RestHighLevelClient;

import org.elasticsearch.index.query.QueryBuilders;
import org.elasticsearch.search.SearchHit;
import org.elasticsearch.search.SearchHits;
import org.elasticsearch.search.builder.SearchSourceBuilder;
import org.elasticsearch.search.fetch.subphase.highlight.HighlightBuilder;
import org.elasticsearch.search.sort.FieldSortBuilder;
import org.elasticsearch.search.sort.SortBuilder;
import org.elasticsearch.search.sort.SortOrder;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
public class UserServiceImpl implements UserService {

    @Resource
    private RestHighLevelClient restHighLevelClient;

    @Resource
    private SelectMapper selectMapper;

    @Override
    public PageResponse<SearchUserRspVO> searchUser(SearchUserReqVO searchUserReqVO)
    {
        String keyword = searchUserReqVO.getKeyword();
        Integer pageNo = searchUserReqVO.getPageNo();

        //构建searchRequest，指定索引名
        SearchRequest searchRequest = new SearchRequest(UserIndex.NAME);


        //构建搜索
        SearchSourceBuilder sourceBuilder = new SearchSourceBuilder();
        sourceBuilder.query(QueryBuilders.multiMatchQuery(
                keyword,UserIndex.FIELD_USER_NICKNAME,UserIndex.FIELD_USER_XIAOHASHU_ID
        ));
        int pageSize = 10;
        int from = (pageNo - 1) *pageSize;
        sourceBuilder.from(from);
        sourceBuilder.size(pageSize);

        //构建排序
        SortBuilder<?> sortBuilder = new FieldSortBuilder(UserIndex.FIELD_USER_FANS_TOTAL)
                .order(SortOrder.DESC);
        sourceBuilder.sort(sortBuilder);

        //设置高亮字段
        HighlightBuilder highlightBuilder = new HighlightBuilder();
        highlightBuilder.field(UserIndex.FIELD_USER_NICKNAME).preTags("<strong>").postTags("</strong>");
        sourceBuilder.highlighter(highlightBuilder);


        searchRequest.source(sourceBuilder);

        //返参
        List<SearchUserRspVO> searchUserRspVOs = null;
        long total = 0L;
        try{
            log.info("==> SearchRequest: {}", searchRequest);
            //执行查询请求
            SearchResponse response = restHighLevelClient.search(searchRequest, RequestOptions.DEFAULT);
            total = response.getHits().getTotalHits().value;
            log.info("==> 命中文档总数, hits: {}", total);

            searchUserRspVOs = Lists.newArrayList();
            //获得命中的文档列表
            SearchHits hits = response.getHits();
            for (SearchHit hit : hits) {
                log.info("==>文档数据：{}",hit.getSourceAsString());
                Map<String,Object> sourseMap = hit.getSourceAsMap();

                //提取特定的字段值
                Long userId = ((Number)sourseMap.get(UserIndex.FIELD_USER_ID)).longValue();
                String nickname = (String)sourseMap.get(UserIndex.FIELD_USER_NICKNAME);
                String avatar = (String)sourseMap.get(UserIndex.FIELD_USER_AVATAR);
                String xiaohashuId = (String)sourseMap.get(UserIndex.FIELD_USER_XIAOHASHU_ID);
                Integer noteTotal = (Integer) sourseMap.get(UserIndex.FIELD_USER_NOTE_TOTAL);
                Integer fansTotal = (Integer) sourseMap.get(UserIndex.FIELD_USER_FANS_TOTAL);

                //获取高亮字段
                String highLightNickname = null;
                if(CollUtil.isNotEmpty(hit.getHighlightFields())
                &&hit.getHighlightFields().containsKey(UserIndex.FIELD_USER_NICKNAME))
                {
                    highLightNickname = hit.getHighlightFields().get(UserIndex.FIELD_USER_NICKNAME).fragments()[0].string();
                }

                SearchUserRspVO searchUserRspVO = SearchUserRspVO.builder()
                        .userId(userId)
                        .nickname(nickname)
                        .avatar(avatar)
                        .xiaohashuId(xiaohashuId)
                        .noteTotal(noteTotal)
                        .fansTotal(NumberUtil.formatNumberString(fansTotal))
                        .highlightNickname(highLightNickname)
                        .build();
                searchUserRspVOs.add(searchUserRspVO);
            }


        }catch (Exception e)
        {
            log.error("==> 查询 Elasticsearch 异常: ",e);
        }


        return PageResponse.success(searchUserRspVOs,pageNo,total);
    }

    @Override
    public Response<Long> rebuildDocument(RebuildUserDocumentReqDTO rebuildUserDocumentReqDTO) {

        Long userId = rebuildUserDocumentReqDTO.getId();
        List<Map<String, Object>> r = selectMapper.selectEsUserIndexData(userId);
        for (Map<String, Object> recordMap : r) {
            IndexRequest ir = new IndexRequest(UserIndex.NAME);
            ir.id(String.valueOf(recordMap.get(UserIndex.FIELD_USER_ID)));
            ir.source(recordMap);

            try {
                restHighLevelClient.index(ir,RequestOptions.DEFAULT);
            } catch (IOException e) {
                log.error("==> 重建用户文档异常: ", e);
            }

        }


        return Response.success();
    }
}
