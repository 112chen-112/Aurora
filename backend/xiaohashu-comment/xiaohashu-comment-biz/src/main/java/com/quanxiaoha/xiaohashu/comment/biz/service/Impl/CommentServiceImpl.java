package com.quanxiaoha.xiaohashu.comment.biz.service.Impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.RandomUtil;
import com.alibaba.nacos.shaded.com.google.common.base.Preconditions;
import com.alibaba.nacos.shaded.com.google.common.collect.Sets;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.google.common.collect.Lists;
import com.google.common.collect.Maps;
import com.quanxiaoha.framework.biz.context.holder.LoginUserContextHolder;
import com.quanxiaoha.framework.common.constants.DateConstants;
import com.quanxiaoha.framework.common.exception.BizException;
import com.quanxiaoha.framework.common.response.PageResponse;
import com.quanxiaoha.framework.common.response.Response;
import com.quanxiaoha.framework.common.util.DateUtil;
import com.quanxiaoha.framework.common.util.JsonUtil;
import com.quanxiaoha.xiaohashu.comment.biz.constants.MQConstants;
import com.quanxiaoha.xiaohashu.comment.biz.constants.RedisKeyConstants;
import com.quanxiaoha.xiaohashu.comment.biz.domain.dataobject.CommentDO;
import com.quanxiaoha.xiaohashu.comment.biz.domain.dataobject.CommentLikeDO;
import com.quanxiaoha.xiaohashu.comment.biz.domain.mapper.CommentDOMapper;
import com.quanxiaoha.xiaohashu.comment.biz.domain.mapper.CommentLikeDOMapper;
import com.quanxiaoha.xiaohashu.comment.biz.domain.mapper.NoteCountDOMapper;
import com.quanxiaoha.xiaohashu.comment.biz.enums.*;
import com.quanxiaoha.xiaohashu.comment.biz.model.dto.LikeUnlikeCommentMqDTO;
import com.quanxiaoha.xiaohashu.comment.biz.model.dto.PublishCommentMqDTO;
import com.quanxiaoha.xiaohashu.comment.biz.model.dto.UnLikeCommentReqVO;
import com.quanxiaoha.xiaohashu.comment.biz.model.vo.*;
import com.quanxiaoha.xiaohashu.comment.biz.retry.SendMqRetryHelper;
import com.quanxiaoha.xiaohashu.comment.biz.rpc.DistributedIdGeneratorRpcService;
import com.quanxiaoha.xiaohashu.comment.biz.rpc.KeyValueRpcService;
import com.quanxiaoha.xiaohashu.comment.biz.rpc.UserRpcService;
import com.quanxiaoha.xiaohashu.comment.biz.service.CommentService;
import com.quanxiaoha.xiaohashu.kv.dto.req.FindCommentContentReqDTO;
import com.quanxiaoha.xiaohashu.kv.dto.resp.FindCommentContentRspDTO;
import com.quanxiaoha.xiaohashu.user.dto.resp.FindUserByIdRespDTO;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.logging.log4j.util.Strings;
import org.apache.rocketmq.client.producer.SendCallback;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.*;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.scripting.support.ResourceScriptSource;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Service
@Slf4j
public class CommentServiceImpl implements CommentService {

    @Resource
    private CommentLikeDOMapper commentLikeDOMapper;

    @Resource
    private DistributedIdGeneratorRpcService distributedIdGeneratorRpcService;
    @Resource
    private RocketMQTemplate rocketMQTemplate;
    @Resource
    private SendMqRetryHelper sendMqRetryHelper;
    @Resource
    private CommentDOMapper commentDOMapper;
    @Resource
    private KeyValueRpcService keyValueRpcService;
    @Resource
    private NoteCountDOMapper noteCountDOMapper;
    @Resource
    private UserRpcService userRpcService;
    @Resource
    private RedisTemplate<String,Object> redisTemplate;

    @Resource
    private ThreadPoolTaskExecutor threadPoolTaskExecutor;

    private static final Cache<Long, String> LOCAL_CACHE = Caffeine.newBuilder()
            .initialCapacity(10000) // 设置初始容量为 10000 个条目
            .maximumSize(10000) // 设置缓存的最大容量为 10000 个条目
            .expireAfterWrite(1, TimeUnit.HOURS) // 设置缓存条目在写入后 1 小时过期
            .build();

    /**
     * 发布评论
     * @param publishCommentReqVO
     * @return
     */
    @Override
    public Response<?> publishComment(PublishCommentReqVO publishCommentReqVO) {
        String content = publishCommentReqVO.getContent();
        String imageUrl = publishCommentReqVO.getImageUrl();
        Preconditions.checkArgument(StringUtils.isNotBlank(content) || StringUtils.isNotBlank(imageUrl),
                "评论正文和图片不能同时为空");

        Long creatorId = LoginUserContextHolder.getUserId();

        String commentId = distributedIdGeneratorRpcService.generateCommentId();

        //发MQ异步入库
        PublishCommentMqDTO dto = PublishCommentMqDTO.builder()
                .noteId(publishCommentReqVO.getNoteId())
                .content(content)
                .createTime(LocalDateTime.now())
                .creatorId(creatorId)
                .imageUrl(imageUrl)
                .replyCommentId(publishCommentReqVO.getReplyCommentId())
                .commentId(Long.valueOf(commentId))
                .build();

//        Message<String> message = MessageBuilder.withPayload(JsonUtil.toJsonString(dto)).build();
        String destination = MQConstants.TOPIC_PUBLISH_COMMENT;
        sendMqRetryHelper.asyncSend(destination,JsonUtil.toJsonString(dto));

        return Response.success();
    }

    @Override
    public PageResponse<FindChildCommentItemRspVO> findChildCommentPageList(FindChildCommentPageListReqVO findChildCommentPageListReqVO) {
        long pageSize = 6L;
//        Long noteId =
        Integer pageNo = findChildCommentPageListReqVO.getPageNo();
        Long parentCommentId = findChildCommentPageListReqVO.getParentCommentId();

        //先从缓存中查子评论总数
        String countCommentKey = RedisKeyConstants.buildCountCommentKey(parentCommentId);
        // 子评论总数
        Number redisCount = (Number) redisTemplate.opsForHash()
                .get(countCommentKey, RedisKeyConstants.FIELD_CHILD_COMMENT_TOTAL);
        long count = Objects.isNull(redisCount) ? 0L : redisCount.longValue();

        //如果缓存内没有，走数据库
        if(Objects.isNull(redisCount))
        {
            Long dbCount = commentDOMapper.selectChildCommentTotalById(parentCommentId);
            // 若数据库中也不存在，则抛出业务异常
            if (Objects.isNull(dbCount)) {
                throw new BizException(ResponseCodeEnum.PARENT_COMMENT_NOT_FOUND);
            }

            count = dbCount;
            // 异步将子评论总数同步到 Redis 中
            threadPoolTaskExecutor.execute(() -> {
                syncCommentCount2Redis(countCommentKey, dbCount);
            });
        }

        //数据库查出来半条没有，打回去
        if(Objects.isNull(count)||count == 0L)
        {
            return PageResponse.success(null,pageNo,0L);
        }

        List<FindChildCommentItemRspVO> childCommentRspVOS = Lists.newArrayList();

        //计算分页偏移量
        long offset = (pageNo-1)*pageSize+1;
        // 子评论分页缓存使用 ZSET + STRING 实现
        // 构建子评论 ZSET Key
        String childCommentZSetKey = RedisKeyConstants.buildChildCommentListKey(parentCommentId);
        // 先判断 ZSET 是否存在
        boolean hasKey = redisTemplate.hasKey(childCommentZSetKey);

        //如果zset不存在，则异步构建缓存
        if(!hasKey)
        {
            threadPoolTaskExecutor.execute(()->{
                syncChildComment2Redis(parentCommentId,childCommentZSetKey);
            });
        }

        //如果存在，并且查询的是60条内，则从redis中查出
        if(hasKey&&offset < 60)
        {
            //从zset中查出笔记ID
            Set<Object> childCommentIdSet = redisTemplate.opsForZSet().rangeByScore(childCommentZSetKey, 0, Double.MAX_VALUE, offset, pageSize);
            //如果从缓存中查出的评论IdSet不为空：则会有两种情况，
            // 1）缓存中有所有需要查询的json评论，这时只需要更新count数据即可
            // 2）缓存中只有一部分数据，需要查库拼接vo并写回缓存
            if(CollUtil.isNotEmpty(childCommentIdSet))
            {
                List<Object> childCommentIds = childCommentIdSet.stream().toList();
                // 构建 MGET 批量查询子评论详情的 Key 集合
                List<String> commentIdKeys = childCommentIds.stream()
                        .map(RedisKeyConstants::buildCommentDetailKey)
                        .toList();

                // MGET 批量获取评论数据：从commentList里面那笔记的json，这里笔记的存放是用redis value存的
                List<Object> commentsJsonList = redisTemplate.opsForValue().multiGet(commentIdKeys);

                // 可能存在部分评论不在缓存中，已经过期被删除，这些评论 ID 需要提取出来，等会查数据库
                List<Long> expiredChildCommentIds = Lists.newArrayList();
                //找出缓存没有的
                for (int i = 0; i < commentsJsonList.size(); i++) {
                    String commentJson = (String) commentsJsonList.get(i);
                    Long commentId = Long.valueOf(childCommentIds.get(i).toString());
                    if (Objects.nonNull(commentJson)) {
                        // 缓存中存在的评论 Json，直接转换为 VO 添加到返参集合中
                        FindChildCommentItemRspVO childCommentRspVO = JsonUtil.parseObjects(commentJson, FindChildCommentItemRspVO.class);
                        childCommentRspVOS.add(childCommentRspVO);
                    } else {
                        // 评论失效，添加到失效评论列表
                        expiredChildCommentIds.add(commentId);
                    }
                }
                //对于缓存中存在的子评论, 需要再次查询 Hash, 获取其count 数据
                if (CollUtil.isNotEmpty(childCommentRspVOS)) {
                    setChildCommentCountData(childCommentRspVOS, expiredChildCommentIds);
                }



                // 对于不存在的子评论，需要批量从数据库中查询，并添加到 commentRspVOS 中：从数据库中查询的不需要更新count数据
                if(CollUtil.isNotEmpty(expiredChildCommentIds))
                {
                    List<CommentDO> commentDOS = commentDOMapper.selectByCommentIds(expiredChildCommentIds);

                    //从数据库中查询出来的评论数据缺少content和用户信息，这里将信息补全和同步缓存放在一起做
                    getChildCommentDataAndSync2Redis(commentDOS, childCommentRspVOS);
                }


//                最后要返回结果之前，对所有的vo按时间排序(分布Id已经决定；按照时间排等同于按照id排序)
                 childCommentRspVOS = childCommentRspVOS.stream().sorted(Comparator.comparing(FindChildCommentItemRspVO::getCommentId)).collect(Collectors.toList());

//                到此为止，所有数据全部找齐，返回：
                return PageResponse.success(childCommentRspVOS,pageNo,count,pageSize);
            }

            


        }

        //否则：走数据库
        List<CommentDO> childCommentDOS = commentDOMapper.selectChildPageList(parentCommentId, offset, pageSize);

        // 调用 KV 服务需要的入参
        List<FindCommentContentReqDTO> findCommentContentReqDTOS = Lists.newArrayList();
        // 调用用户服务的入参
        Set<Long> userIds = Sets.newHashSet();
        Long noteId = null;
        for (CommentDO childCommentDO : childCommentDOS) {

            noteId = childCommentDO.getNoteId();
            Boolean isContentEmpty = childCommentDO.getIsContentEmpty();
            if(!isContentEmpty)
            {
                FindCommentContentReqDTO dto = FindCommentContentReqDTO
                        .builder()
                        .contentId(childCommentDO.getContentUuid())
                        .yearMonth(DateUtil.formatRelativeTime(childCommentDO.getCreateTime()))
                        .build();
                findCommentContentReqDTOS.add(dto);

            }
            userIds.add(childCommentDO.getUserId());
            Long replyCommentId = childCommentDO.getReplyCommentId();
            Long parentId = childCommentDO.getParentId();
            if(!Objects.equals(replyCommentId,parentId))
            {
                //如果这两个id不等，则说明这是二级评论回复二级评论，则前端需要展示回复的哪个用户，如  “回复 犬小哈：”
                //后续还需要查询出其回复的用户的信息
                userIds.add(childCommentDO.getReplyUserId());
            }

        }
        //调用KV服务，查content
        List<FindCommentContentRspDTO> contentList
                = keyValueRpcService.batchFindCommentContent(noteId, findCommentContentReqDTOS);

        //转Map
        Map<String, String> contentMap = contentList.stream().collect(
                Collectors.toMap(FindCommentContentRspDTO::getContentId,FindCommentContentRspDTO::getContent));

        //调用用户服务，查用户信息
        List<FindUserByIdRespDTO> userList = userRpcService.findUserByIds(userIds.stream().toList());

        //转Map
        Map<Long, FindUserByIdRespDTO> userMap
                = userList.stream().collect(Collectors.toMap(FindUserByIdRespDTO::getId,f->f));

        for (CommentDO childCommentDO : childCommentDOS) {
            // 构建 VO 实体类
            Long userId = childCommentDO.getUserId();
            FindChildCommentItemRspVO childCommentRspVO = FindChildCommentItemRspVO.builder()
                    .userId(userId)
                    .commentId(childCommentDO.getId())
                    .imageUrl(childCommentDO.getImageUrl())
                    .createTime(DateUtil.formatRelativeTime(childCommentDO.getCreateTime()))
                    .likeTotal(childCommentDO.getLikeTotal())
                    .build();

            // 填充用户信息(包括评论发布者、回复的用户)
            if (CollUtil.isNotEmpty(userMap)) {
                FindUserByIdRespDTO findUserByIdRspDTO = userMap.get(userId);
                // 评论发布者用户信息(头像、昵称)
                if (Objects.nonNull(findUserByIdRspDTO)) {
                    childCommentRspVO.setAvatar(findUserByIdRspDTO.getAvatar());
                    childCommentRspVO.setNickname(findUserByIdRspDTO.getNickName());
                }

                // 评论回复的哪个
                Long replyCommentId = childCommentDO.getReplyCommentId();
                Long parentId = childCommentDO.getParentId();

                if (Objects.nonNull(replyCommentId)
                        && !Objects.equals(replyCommentId, parentId)) {
                    Long replyUserId = childCommentDO.getReplyUserId();
                    FindUserByIdRespDTO replyUser = userMap.get(replyUserId);
                    childCommentRspVO.setReplyUserName(replyUser.getNickName());
                    childCommentRspVO.setReplyUserId(replyUser.getId());
                }
            }

            // 评论内容
            if (CollUtil.isNotEmpty(contentMap)) {
                String contentUuid = childCommentDO.getContentUuid();
                if (StringUtils.isNotBlank(contentUuid)) {
                    childCommentRspVO.setContent(contentMap.get(contentUuid));
                }
            }

            childCommentRspVOS.add(childCommentRspVO);
        }

        return PageResponse.success(childCommentRspVOS,pageNo,0L);
    }

    /**
     * 这个方法用于更新在Redis中以json格式存储的vo数据的count值
     * @param childCommentRspVOS
     * @param expiredCommentIds
     */
    private void setChildCommentCountData(List<FindChildCommentItemRspVO> childCommentRspVOS, List<Long> expiredCommentIds) {

        List<Long> notExpiredCommentIds = Lists.newArrayList();

        childCommentRspVOS.forEach(vo->{
            Long commentId = vo.getCommentId();
            notExpiredCommentIds.add(commentId);
        });

        //根据缓存中有的commentId获取count数据
        Map<Long, Map<Object, Object>> commentIdAndCountMap = getCommentCountDataAndSync2RedisHash(notExpiredCommentIds);

        // 遍历 VO, 设置对应子评论的点赞数
        for (FindChildCommentItemRspVO commentRspVO : childCommentRspVOS) {
            // 评论 ID
            Long commentId = commentRspVO.getCommentId();

            // 若当前这条评论是从数据库中查询出来的, 则无需设置点赞数，以数据库查询出来的为主
            if (CollUtil.isNotEmpty(expiredCommentIds)
                    && expiredCommentIds.contains(commentId)) {
                continue;
            }

            // 设置子评论的点赞数
            Map<Object, Object> hash = commentIdAndCountMap.get(commentId);
            if (CollUtil.isNotEmpty(hash)) {
                Long likeTotal = Long.valueOf(hash.get(RedisKeyConstants.FIELD_LIKE_TOTAL).toString());
                commentRspVO.setLikeTotal(likeTotal);
            }
        }
    }

    /**
     * 这个方法用于同步缓存中没有过期的，以Json格式存储因而无法直接更新count数据的count，并更新真正存储count字段的hash
     * @param notExpiredCommentIds 缓存中没有过期的缓存CommentId
     * @return
     */
    private Map<Long, Map<Object, Object>> getCommentCountDataAndSync2RedisHash(List<Long> notExpiredCommentIds) {

        List<String> commentCountKeys = notExpiredCommentIds.stream().map(RedisKeyConstants::buildCountCommentKey).toList();

        List<Object> result = redisTemplate.executePipelined(new SessionCallback<Object>() {
            @Override
            public Object execute(RedisOperations operations) throws DataAccessException {
                commentCountKeys.forEach(key -> operations.opsForHash().entries(key));
                return null;
            }
        });

        //这是返参
        List<Long> expiredCountCommentIds = Lists.newArrayList();

        Map<Long, Map<Object, Object>> commentIdAndCountMap = Maps.newHashMap();
        //接下来遍历刚才查出来的entry
        for(int i = 0;i<notExpiredCommentIds.size();i++)
        {
            Long id = Long.valueOf(notExpiredCommentIds.get(i).toString());
            Map<Object,Object> hash = (Map<Object,Object>) result.get(i);
            if(CollUtil.isEmpty(hash))
            {
                expiredCountCommentIds.add(id);
                continue;
            }
            //已经查到的count hash数据，加入返回Map之中
            commentIdAndCountMap.put(id,hash);
        }
        //现在检查expiredCountCommentIds，这里是缓存缺失的数据。
        //查数据库。
        if(CollUtil.isNotEmpty(expiredCountCommentIds))
        {
            List<CommentDO> commentDOS = commentDOMapper.selectCommentCountByIds(expiredCountCommentIds);
            commentDOS.forEach(commentDO -> {
                Integer level = commentDO.getLevel();
                Map<Object,Object> m = Maps.newHashMap();
                m.put(RedisKeyConstants.FIELD_LIKE_TOTAL,commentDO.getLikeTotal());
                if(Objects.equals(level, CommentLevelEnum.ONE))
                {
                    m.put(RedisKeyConstants.FIELD_CHILD_COMMENT_TOTAL,commentDO.getChildCommentTotal());
                }

                commentIdAndCountMap.put(commentDO.getId(),m);
            });

            //在方法返回前异步将数据同步到redis里
            threadPoolTaskExecutor.execute(()->{
                redisTemplate.executePipelined(new SessionCallback<Object>() {
                    @Override
                    public Object execute(RedisOperations operations) throws DataAccessException {
                        commentDOS.forEach(commentDO -> {

                            String key = RedisKeyConstants.buildCountCommentKey(commentDO.getId());
                            Integer level = commentDO.getLevel();
                            Map<String, Long> fieldsMap = Objects.equals(level, CommentLevelEnum.ONE.getCode()) ?
                                    Map.of(RedisKeyConstants.FIELD_CHILD_COMMENT_TOTAL, commentDO.getChildCommentTotal(),
                                            RedisKeyConstants.FIELD_LIKE_TOTAL, commentDO.getLikeTotal()) : Map.of(RedisKeyConstants.FIELD_LIKE_TOTAL, commentDO.getLikeTotal());
                            operations.opsForHash().putAll(key,fieldsMap);
                            // 设置随机过期时间 (5小时以内)
                            long expireTime = 60*60 + RandomUtil.randomInt(4 * 60 * 60);
                            operations.expire(key, expireTime, TimeUnit.SECONDS);
                        });
                        return null;
                    }
                });
            });
        }
        return commentIdAndCountMap;
    }

    /**
     * 这个方法用于为在数据库中查出来的commentDO查询用户数据和content，并拼接为vo，加入最后的返参
     * @param commentDOS 从数据库中查出来的DO，热乎
     * @param childCommentRspVOS 返参vo数组
     */
    private void getChildCommentDataAndSync2Redis(List<CommentDO> commentDOS, List<FindChildCommentItemRspVO> childCommentRspVOS) {
        // 调用 KV 服务需要的入参
        List<FindCommentContentReqDTO> findCommentContentReqDTOS = Lists.newArrayList();
        // 调用用户服务的入参
        Set<Long> userIds = Sets.newHashSet();

        // 归属的笔记 ID
        Long noteId = null;

        // 循环提取 RPC 调用需要的入参数据
        for (CommentDO childCommentDO : commentDOS) {
            noteId = childCommentDO.getNoteId();
            // 构建调用 KV 服务批量查询评论内容的入参
            boolean isContentEmpty = childCommentDO.getIsContentEmpty();
            if (!isContentEmpty) {
                FindCommentContentReqDTO findCommentContentReqDTO = FindCommentContentReqDTO.builder()
                        .contentId(childCommentDO.getContentUuid())
                        .yearMonth(DateConstants.DATE_FORMAT_Y_M.format(childCommentDO.getCreateTime()))
                        .build();
                findCommentContentReqDTOS.add(findCommentContentReqDTO);
            }
            // 构建调用用户服务批量查询用户信息的入参 (包含评论发布者、回复的目标用户)
            userIds.add(childCommentDO.getUserId());

            Long parentId = childCommentDO.getParentId();
            Long replyCommentId = childCommentDO.getReplyCommentId();
            // 若当前评论的 replyCommentId 不等于 parentId，则前端需要展示回复的哪个用户，如  “回复 犬小哈：”
            if (!Objects.equals(parentId, replyCommentId)) {
                userIds.add(childCommentDO.getReplyUserId());
            }

        }
        // RPC: 调用 KV 服务，批量获取评论内容
        List<FindCommentContentRspDTO> findCommentContentRspDTOS =
                keyValueRpcService.batchFindCommentContent(noteId, findCommentContentReqDTOS);

        // DTO 集合转 Map, 方便后续拼装数据
        Map<String, String> commentUuidAndContentMap = null;
        if (CollUtil.isNotEmpty(findCommentContentRspDTOS)) {
            commentUuidAndContentMap = findCommentContentRspDTOS.stream()
                    .collect(Collectors.toMap(FindCommentContentRspDTO::getContentId, FindCommentContentRspDTO::getContent));
        }

        // RPC: 调用用户服务，批量获取用户信息（头像、昵称等）
        List<FindUserByIdRespDTO> findUserByIdRspDTOS = userRpcService.findUserByIds(userIds.stream().toList());

        // DTO 集合转 Map, 方便后续拼装数据
        Map<Long, FindUserByIdRespDTO> userIdAndDTOMap = null;
        if (CollUtil.isNotEmpty(findUserByIdRspDTOS)) {
            userIdAndDTOMap = findUserByIdRspDTOS.stream()
                    .collect(Collectors.toMap(FindUserByIdRespDTO::getId, dto -> dto));
        }
        // DO 转 VO
        for (CommentDO childCommentDO : commentDOS) {
            // 构建 VO 实体类
            Long userId = childCommentDO.getUserId();
            FindChildCommentItemRspVO childCommentRspVO = FindChildCommentItemRspVO.builder()
                    .userId(userId)
                    .commentId(childCommentDO.getId())
                    .imageUrl(childCommentDO.getImageUrl())
                    .createTime(DateUtil.formatRelativeTime(childCommentDO.getCreateTime()))
                    .likeTotal(childCommentDO.getLikeTotal())
                    .build();

            // 填充用户信息(包括评论发布者、回复的用户)
            if (CollUtil.isNotEmpty(userIdAndDTOMap)) {
                FindUserByIdRespDTO findUserByIdRspDTO = userIdAndDTOMap.get(userId);
                // 评论发布者用户信息(头像、昵称)
                if (Objects.nonNull(findUserByIdRspDTO)) {
                    childCommentRspVO.setAvatar(findUserByIdRspDTO.getAvatar());
                    childCommentRspVO.setNickname(findUserByIdRspDTO.getNickName());
                }

                // 评论回复的哪个
                Long replyCommentId = childCommentDO.getReplyCommentId();
                Long parentId = childCommentDO.getParentId();

                if (Objects.nonNull(replyCommentId)
                        && !Objects.equals(replyCommentId, parentId)) {
                    Long replyUserId = childCommentDO.getReplyUserId();
                    FindUserByIdRespDTO replyUser = userIdAndDTOMap.get(replyUserId);
                    childCommentRspVO.setReplyUserName(replyUser.getNickName());
                    childCommentRspVO.setReplyUserId(replyUser.getId());
                }
            }

            // 评论内容
            if (CollUtil.isNotEmpty(commentUuidAndContentMap)) {
                String contentUuid = childCommentDO.getContentUuid();
                if (StringUtils.isNotBlank(contentUuid)) {
                    childCommentRspVO.setContent(commentUuidAndContentMap.get(contentUuid));
                }
            }

            childCommentRspVOS.add(childCommentRspVO);
        }
        // 异步将笔记详情，同步到 Redis 中
        threadPoolTaskExecutor.execute(() -> {
            // 准备批量写入的数据
            Map<String, String> data = Maps.newHashMap();
            childCommentRspVOS.forEach(commentRspVO -> {
                // 评论 ID
                Long commentId = commentRspVO.getCommentId();
                // 构建 Key
                String key = RedisKeyConstants.buildCommentDetailKey(commentId);
                data.put(key, JsonUtil.toJsonString(commentRspVO));
            });

            batchAddCommentDetailJson2Redis(data);
        });

    }

    /**
     * 批量将 commentDetail Json用redis PipeLine加入缓存
     * @param data
     */
    private void batchAddCommentDetailJson2Redis(Map<String, String> data) {
        // 使用 Redis Pipeline 提升写入性能
        redisTemplate.executePipelined((RedisCallback<?>) (connection) -> {
            for (Map.Entry<String, String> entry : data.entrySet()) {
                // 将 Java 对象序列化为 JSON 字符串
                String jsonStr = JsonUtil.toJsonString(entry.getValue());

                // 随机生成过期时间 (5小时以内)
                int randomExpire = 60*60 + RandomUtil.randomInt(4 * 60 * 60);

                // 批量写入并设置过期时间
                connection.setEx(
                        redisTemplate.getStringSerializer().serialize(entry.getKey()),
                        randomExpire,
                        redisTemplate.getStringSerializer().serialize(jsonStr)
                );
            }
            return null;
        });
    }

    //同步指定Id的一级评论到redis中
    private void syncChildComment2Redis(Long parentCommentId, String childCommentZSetKey) {

        List<CommentDO> commentDOS = commentDOMapper.selectChildCommentsByParentIdAndLimit(parentCommentId, 60);
        if(Objects.nonNull(commentDOMapper))
        {
            redisTemplate.executePipelined(new SessionCallback<Object>() {
                @Override
                public Object execute(RedisOperations operations) throws DataAccessException {

                    for (CommentDO commentDO : commentDOS) {
                        Long commentId = commentDO.getId();
                        Long timestamp = DateUtil.LocalDateTime2Timestamp(commentDO.getCreateTime());
                        operations.opsForZSet().add(childCommentZSetKey,commentId,timestamp);
                    }
                    int randomExpiryTime = 60*60 + RandomUtil.randomInt(4 * 60 * 60); // 5小时以内
                    operations.expire(childCommentZSetKey, randomExpiryTime, TimeUnit.SECONDS);
                    return null;
                }
            });
        }

    }

    //同步一级评论的子评论数据
    private void syncCommentCount2Redis(String countCommentKey, Long dbCount) {
        redisTemplate.executePipelined(new SessionCallback<>() {
            @Override
            public Object execute(RedisOperations operations) {
                // 同步 hash 数据
                operations.opsForHash()
                        .put(countCommentKey, RedisKeyConstants.FIELD_CHILD_COMMENT_TOTAL, dbCount);

                // 随机过期时间 (保底1小时 + 随机时间)，单位：秒
                long expireTime = 60*60 + RandomUtil.randomInt(4*60*60);
                operations.expire(countCommentKey, expireTime, TimeUnit.SECONDS);
                return null;
            }
        });
    }

    @Override
    public PageResponse<FindCommentItemRspVO> findCommentPageList(FindCommentPageListReqVO findCommentPageListReqVO) {

        Integer pageNo = findCommentPageListReqVO.getPageNo();
        Long noteId = findCommentPageListReqVO.getNoteId();
        long pageSize = 10L;

        //先从缓存里面查，缓存一共缓存两个东西，一个是某笔记的评论总数，一个是按热度排序的commentList,是一个Zset
        String noteCommentTotalKey = RedisKeyConstants.buildNoteCommentTotalKey(noteId);
        // 先从 Redis 中查询该笔记的评论总数
        Number commentTotal = (Number) redisTemplate.opsForHash()
                .get(noteCommentTotalKey, RedisKeyConstants.FIELD_COMMENT_TOTAL);
        long count = Objects.isNull(commentTotal) ? 0L : commentTotal.longValue();

        if(Objects.isNull(commentTotal))
        {
            //如果没有缓存改该笔记的评论条数，则从数据库里面查，并写redis缓存
            Long dbCount = noteCountDOMapper.selectCommentTotalByNoteId(noteId);
            if(Objects.isNull(dbCount)) throw new BizException(ResponseCodeEnum.COMMENT_NOT_FOUND);
            count = dbCount;
            threadPoolTaskExecutor.submit(()->
            {
                syncNoteCommentTotal2Redis(noteCommentTotalKey, dbCount);
            });
        }


        //为0直接返回
        if(count == 0)
        {
            return PageResponse.success(null,pageNo,pageSize);
        }

        List<FindCommentItemRspVO> r = null;

        //如果评论数大于零，才去数据库进行查询
        if(count>0)
        {
            //先查一级评论，再查对应的二级评论,每条评论还要查对应的发布者信息
            r = Lists.newArrayList();
            long offset = PageResponse.getOffset(pageNo,pageSize);

            //先从redis中找数据，看看存不存在

            String commentListRedisKey = RedisKeyConstants.buildCommentListKey(noteId);
            boolean hasKey = redisTemplate.hasKey(commentListRedisKey);

            //如果不存在，就异步将评论同步到redis里
            if(!hasKey)
            {
                threadPoolTaskExecutor.execute(()->{
                    syncHeatComments2Redis(commentListRedisKey, noteId);
                });
            }

            if(hasKey && offset<500)
            {
                //那么查的是redis中的数据
                Set<Object> commentIds = redisTemplate.opsForZSet().reverseRangeByScore(commentListRedisKey, Double.MIN_VALUE, Double.MAX_VALUE, offset, pageSize);
                if(CollUtil.isNotEmpty(commentIds))
                {
                    // Set 转 List
                    List<Object> commentIdList = Lists.newArrayList(commentIds);

                    //先查询本地缓存。
                    //新建一个集合放本地缓存里没有的
                    List<Long> localCacheExpiredCommentIds = Lists.newArrayList();
                    // 构建查询本地缓存的 Key 集合
                    List<Long> localCacheKeys = commentIdList.stream()
                            .map(commentId -> Long.valueOf(commentId.toString()))
                            .toList();
                    //查询本地缓存
                    Map<Long,String> commentIdAndDetailJsonMap = LOCAL_CACHE.getAll(localCacheKeys,missingKeys->{

                        //本地缓存中缺失的Key，返回空字符串
                        Map<Long, String> missingData = Maps.newHashMap();
                        missingKeys.forEach(key->{
                            localCacheExpiredCommentIds.add(key);
                            missingData.put(key, Strings.EMPTY);
                        });

                        return missingData;
                    });

                    //如果localCacheExpiredCommentIds大小与commentIdList大小不等，则说明本地缓存中有数据
                    if(CollUtil.size(commentIdAndDetailJsonMap) != commentIdList.size())
                    {
                        for (String json : commentIdAndDetailJsonMap.values()) {
                            if(StringUtils.isBlank(json)) continue;
                            FindCommentItemRspVO commentRspVO = JsonUtil.parseObjects(json, FindCommentItemRspVO.class);
                            r.add(commentRspVO);
                        }
                    }

                    //如果localCacheExpiredCommentIds大小等于0，则说明评论详情数据都在本地缓存中
                    if (CollUtil.size(localCacheExpiredCommentIds) == 0) {

                        //补齐时效性更好的redis或数据库中的count数据
                        if(CollUtil.isNotEmpty(r))
                        {
                            setCommentCountData(r,localCacheExpiredCommentIds);
                        }
                        //直接返回
                        return PageResponse.success(r, pageNo, count, pageSize);
                    }

                    //否则，继续从redis中查询

                    // 构建 MGET 批量查询评论详情的 Key 集合
                    List<String> commentIdKeys = localCacheExpiredCommentIds.stream()
                            .map(RedisKeyConstants::buildCommentDetailKey)
                            .toList();

                    // MGET 批量获取评论数据
                    List<Object> commentsJsonList = redisTemplate.opsForValue().multiGet(commentIdKeys);

                    //可能存在部分评论数据不在缓存中，提取出这些评论的Id，等会从数据库中查
                    List<Long> expiredCommentIds = Lists.newArrayList();
                    for(int i = 0;i<commentsJsonList.size();i++)
                    {
                        String commentJson = (String)commentsJsonList.get(i);
                        if(StringUtils.isNotBlank(commentJson))
                        {
                            //如果Json存在，则直接转为VO存放至返参集合中
                            FindCommentItemRspVO commentRspVO = JsonUtil.parseObjects(commentJson, FindCommentItemRspVO.class);
                            r.add(commentRspVO);
                        }else
                        {
                            //否则等待后面查库
                            expiredCommentIds.add(Long.valueOf(commentIdList.get(i).toString()));
                        }
                    }
                    //对于从缓存中反序列出来的json,因为其count数据无法更新，所以需要在查库（库里的count时效性好）之前，同步一次计数服务写的redis缓存
                    if (CollUtil.isNotEmpty(r)) {
                        setCommentCountData(r, expiredCommentIds);
                    }

                    //循环结束之后，批量查库，然后同步至Redis内，然后添加到返参中
                    if (CollUtil.isNotEmpty(expiredCommentIds)) {
                        List<CommentDO> commentDOS = commentDOMapper.selectByCommentIds(expiredCommentIds);
                        getCommentDataAndSync2Redis(commentDOS, noteId, r);
                    }
                    r = r.stream().sorted(Comparator.comparing(FindCommentItemRspVO::getHeat).reversed()).collect(Collectors.toList());

                    syncCommentDetail2LocalCache(r);

                    return PageResponse.success(r,pageNo,pageSize);

                }


            }
            List<CommentDO> firstLevelCommentDOS = commentDOMapper.selectPageList(noteId, offset, pageSize);
            //对一级评论的commentDO进行处理，并构造返参VO，最后同步至redis中
            getCommentDataAndSync2Redis(firstLevelCommentDOS,noteId,r);
        }
        syncCommentDetail2LocalCache(r);
        return PageResponse.success(r,pageNo,pageSize);

    }

    /**
     * 设置评论 VO 的计数
     *
     * @param r 返参 VO 集合
     * @param expiredCommentIds 缓存中已失效的评论 ID 集合
     */
    private void setCommentCountData(List<FindCommentItemRspVO> r,List<Long> expiredCommentIds) {
        // 缓存中存在的评论 ID
        List<Long> notExpiredCommentIds = Lists.newArrayList();

        //将所有已经组装好的vo的Id提取出来，暂时放在已经有缓存的ids中
        r.forEach(commentRspVO->{
            Long commentId = commentRspVO.getCommentId();
            notExpiredCommentIds.add(commentId);
            FindCommentItemRspVO firstReplyComment = commentRspVO.getFirstReplyComment();
            if(Objects.nonNull(firstReplyComment))
            {
                notExpiredCommentIds.add(firstReplyComment.getCommentId());
            }
        });

        // 已失效的 Hash 评论 ID
        Map<Long, Map<Object, Object>> commentIdAndCountMap = getCommentCountDataAndSync2RedisHash(notExpiredCommentIds);

//        //这是缓存中没有的，最后需要查库装填缓存
//        List<Long> expiredCountCommentIds = Lists.newArrayList();
//
//        // 构建需要查询的 Hash Key 集合
//        List<String> commentCountKeys = notExpiredCommentIds.stream()
//                .map(RedisKeyConstants::buildCountCommentKey).toList();
//
//        //接下来用redis管道批量查缓存，谁有谁没有一目了然
//
//        //这里的Object实际是Map，如果存在数据的话，每个Hash条目entries出来都是Map
//        List<Object> result = redisTemplate.executePipelined(new SessionCallback<Object>() {
//            @Override
//            public Object execute(RedisOperations operations) throws DataAccessException {
//                commentCountKeys.forEach(key -> operations.opsForHash().entries(key));
//                return null;
//            }
//        });
//        // 评论 ID - 计数数据字典
//        Map<Long, Map<Object, Object>> commentIdAndCountMap = Maps.newHashMap();
//        //接下来遍历刚才查出来的entry
//        for(int i = 0;i<notExpiredCommentIds.size();i++)
//        {
//            Long id = Long.valueOf(notExpiredCommentIds.get(i).toString());
//            Map<Object,Object> hash = (Map<Object,Object>) result.get(i);
//            if(CollUtil.isEmpty(hash))
//            {
//                expiredCountCommentIds.add(id);
//                continue;
//            }
//            //如果缓存中有数据，就加入到准备好的一张Map里，便于后面一次性更新返回数据 r
//            commentIdAndCountMap.put(id,hash);
//        }
//
//        //现在检查expiredCountCommentIds，这里是缓存缺失的数据。
//        //查数据库。
//        if(CollUtil.isNotEmpty(expiredCountCommentIds))
//        {
//            List<CommentDO> commentDOS = commentDOMapper.selectCommentCountByIds(expiredCountCommentIds);
//            commentDOS.forEach(commentDO -> {
//                Integer level = commentDO.getLevel();
//                Map<Object,Object> m = Maps.newHashMap();
//                m.put(RedisKeyConstants.FIELD_LIKE_TOTAL,commentDO.getLikeTotal());
//                if(Objects.equals(level, CommentLevelEnum.ONE))
//                {
//                    m.put(RedisKeyConstants.FIELD_CHILD_COMMENT_TOTAL,commentDO.getChildCommentTotal());
//                }
//
//                commentIdAndCountMap.put(commentDO.getId(),m);
//            });
//        }
//        //此后，异步将查出的数据同步到redis缓存中
//        threadPoolTaskExecutor.execute(()->{
//            redisTemplate.executePipelined(new SessionCallback<Object>() {
//                @Override
//                public Object execute(RedisOperations operations) throws DataAccessException {
//
//
//
//
//                    return null;
//                }
//            });
//        });



        //与此同时，遍历返参数组，补充count数据
        for (FindCommentItemRspVO commentItemRspVO : r) {

            Long commentId = commentItemRspVO.getCommentId();
            // 若当前这条评论是从数据库中查询出来的, 则无需设置二级评论数、点赞数，以数据库查询出来的为主
            if (CollUtil.isNotEmpty(expiredCommentIds)
                    && expiredCommentIds.contains(commentId)) {
                continue;
            }
            //设置一级评论的点赞数，子评论数
            Map<Object, Object> hash = commentIdAndCountMap.get(commentId);
            if(CollUtil.isNotEmpty(hash))
            {
                //提取点赞数
                Object o = hash.get((Object) RedisKeyConstants.FIELD_LIKE_TOTAL);
                Long likeTotal = Objects.isNull(o)?0L:Long.parseLong(o.toString());
                //子评论数
                Object childCommentTotalObj = hash.get(RedisKeyConstants.FIELD_CHILD_COMMENT_TOTAL);
                Long childCommentTotal = Objects.isNull(childCommentTotalObj) ? 0 : Long.parseLong(childCommentTotalObj.toString());

                commentItemRspVO.setChildCommentTotal(childCommentTotal);
                commentItemRspVO.setLikeTotal(likeTotal);
                //如果有二级评论的话；
                FindCommentItemRspVO firstCommentVO = commentItemRspVO.getFirstReplyComment();
                if (Objects.nonNull(firstCommentVO)) {
                    Long firstCommentId = firstCommentVO.getCommentId();
                    Map<Object, Object> firstCommentHash = commentIdAndCountMap.get(firstCommentId);
                    if (CollUtil.isNotEmpty(firstCommentHash)) {
                        Long firstCommentLikeTotal = Long.valueOf(firstCommentHash.get(RedisKeyConstants.FIELD_LIKE_TOTAL).toString());
                        firstCommentVO.setLikeTotal(firstCommentLikeTotal);
                    }
                }
            }
        }
    }

    private void syncCommentDetail2LocalCache(List<FindCommentItemRspVO> r) {

        threadPoolTaskExecutor.execute(()->{

            Map<Long,String> localCacheData = Maps.newHashMap();

            r.forEach(vo->{
                localCacheData.put(
                    vo.getCommentId(),
                    JsonUtil.toJsonString(vo)
                );
            });
            LOCAL_CACHE.putAll(localCacheData);
        });

    }

    private void getCommentDataAndSync2Redis(List<CommentDO> firstLevelCommentDOS, Long noteId, List<FindCommentItemRspVO> r) {
        //过滤出有二级评论的
        List<Long> firstReplyCommentIds = firstLevelCommentDOS.stream().map(CommentDO::getFirstReplyCommentId).filter(fid -> fid != 0).toList();

        Map<Long,CommentDO> secondLevelCommentDOSMap = null;
        List<CommentDO> secondLevelCommentDOS = null;


        if(CollUtil.isNotEmpty(firstReplyCommentIds))
        {
            secondLevelCommentDOS = commentDOMapper.selectTwoLevelCommentByIds(firstReplyCommentIds);
            secondLevelCommentDOSMap = secondLevelCommentDOS.stream().collect(Collectors.toMap(CommentDO::getId, commentDO -> commentDO));
        }
        //调用KV服务，查出content
        List<FindCommentContentReqDTO> findCommentContentReqDTOS = Lists.newArrayList();

        List<CommentDO> allCommentDOS = Lists.newArrayList();
        List<Long> userIds = Lists.newArrayList();

        //所有的评论汇总到一个list，然后循环查content
        allCommentDOS.addAll(firstLevelCommentDOS);
        if(CollUtil.isNotEmpty(secondLevelCommentDOS))
        {
            allCommentDOS.addAll(secondLevelCommentDOS);
        }
        //查出所有有内容的评论的内容，然后顺便得到所有的userId，方便从userService查user信息
        allCommentDOS.forEach(commentDO -> {
            boolean isContentEmpty = commentDO.getIsContentEmpty();
            if(!isContentEmpty)
            {
                FindCommentContentReqDTO dto = FindCommentContentReqDTO
                        .builder()
                        .yearMonth(DateConstants.DATE_FORMAT_Y_M.format(commentDO.getCreateTime()))
                        .contentId(commentDO.getContentUuid()).build();
                findCommentContentReqDTOS.add(dto);
            }
            userIds.add(commentDO.getUserId());

        });


        //uuid-content Map
        List<FindCommentContentRspDTO> commentContentRspDTOS = keyValueRpcService.batchFindCommentContent(noteId, findCommentContentReqDTOS);
        Map<String, String> commentUuidAndContentMap = null;
        if (CollUtil.isNotEmpty(commentContentRspDTOS))
        {
            commentUuidAndContentMap = commentContentRspDTOS.stream().collect(Collectors.toMap(FindCommentContentRspDTO::getContentId,FindCommentContentRspDTO::getContent));
        }

        //userId - userInfo Map
        Map<Long, FindUserByIdRespDTO> userIdAndDTOMap = Maps.newHashMap();
        List<FindUserByIdRespDTO> findUserByIdRspDTOS = userRpcService.findUserByIds(userIds);
        if (CollUtil.isNotEmpty(findUserByIdRspDTOS)) {
            userIdAndDTOMap = findUserByIdRspDTOS.stream()
                    .collect(Collectors.toMap(FindUserByIdRespDTO::getId, dto -> dto));
        }

        for (CommentDO commentDO : firstLevelCommentDOS) {
            Long userId = commentDO.getUserId();
            FindCommentItemRspVO oneLevelCommentRspVO = FindCommentItemRspVO.builder()
                    .userId(userId)
                    .commentId(commentDO.getId())
                    .imageUrl(commentDO.getImageUrl())
                    .likeTotal(commentDO.getLikeTotal())
                    .childCommentTotal(commentDO.getChildCommentTotal())
                    .createTime(DateUtil.formatRelativeTime(commentDO.getCreateTime()))
                    .heat(commentDO.getHeat())
                    .build();
            setUserInfo(oneLevelCommentRspVO,userIdAndDTOMap,userId);
            setCommentContent(commentUuidAndContentMap, commentDO, oneLevelCommentRspVO);
            //然后要处理二级评论
            CommentDO secondLevelCommentDO = secondLevelCommentDOSMap.get(commentDO.getFirstReplyCommentId());
            if(Objects.nonNull(secondLevelCommentDO))
            {
                FindCommentItemRspVO secondLevelCommentRspVO = FindCommentItemRspVO.builder()
                        .userId(secondLevelCommentDO.getUserId())
                        .commentId(secondLevelCommentDO.getId())
                        .imageUrl(secondLevelCommentDO.getImageUrl())
                        .likeTotal(secondLevelCommentDO.getLikeTotal())
                        .childCommentTotal(secondLevelCommentDO.getChildCommentTotal())
                        .createTime(DateUtil.formatRelativeTime(secondLevelCommentDO.getCreateTime()))
                        .build();

                setUserInfo(secondLevelCommentRspVO,userIdAndDTOMap,secondLevelCommentDO.getUserId());
                setCommentContent(commentUuidAndContentMap, secondLevelCommentDO, oneLevelCommentRspVO);
            }


            //最后，将拼接好的返参加入list 最后返回

            r.add(oneLevelCommentRspVO);
        }

        //异步将笔记详情的返参VO同步至redis中
        threadPoolTaskExecutor.execute(()->{
            Map<String,String> data = Maps.newHashMap();
            r.forEach(vo->{
                Long commentId = vo.getCommentId();
                String key = RedisKeyConstants.buildCommentDetailKey(commentId);
                data.put(key,JsonUtil.toJsonString(vo));
            });
                redisTemplate.executePipelined((RedisCallback<?>) (connection) -> {
                    for (Map.Entry<String, String> entry : data.entrySet()) {
                        // 将 Java 对象序列化为 JSON 字符串
                        String jsonStr = JsonUtil.toJsonString(entry.getValue());

                        // 随机生成过期时间 (5小时以内)
                        int randomExpire = RandomUtil.randomInt(5 * 60 * 60);

                        // 批量写入并设置过期时间
                        connection.setEx(
                                redisTemplate.getStringSerializer().serialize(entry.getKey()),
                                randomExpire,
                                redisTemplate.getStringSerializer().serialize(jsonStr)
                        );
                    }
                    return null;
                });


        });

    }

    private void syncHeatComments2Redis(String key, Long noteId) {

        List<CommentDO> commentDOS = commentDOMapper.selectHeatComments(noteId);
        if(CollUtil.isNotEmpty(commentDOS))
        {
            redisTemplate.executePipelined((RedisCallback<Object>) connection->{

                ZSetOperations<String, Object> zSetOps = redisTemplate.opsForZSet();
                for (CommentDO commentDO : commentDOS) {

                    Long commentId = commentDO.getId();
                    Double heat = commentDO.getHeat();
                    zSetOps.add(key,commentId,heat);

                }

                // 设置随机过期时间，单位：秒
                int randomExpiryTime = RandomUtil.randomInt(5 * 60 * 60); // 5小时以内
                redisTemplate.expire(key, randomExpiryTime, TimeUnit.SECONDS);
                return null;
            });

        }
    }

    private void syncNoteCommentTotal2Redis(String noteCommentTotalKey, Long dbCount) {

        if(Objects.isNull(dbCount))
        {
            return;
        }
        redisTemplate.executePipelined(new SessionCallback<>() {
            @Override
            public Object execute(RedisOperations operations) throws DataAccessException {

                operations.opsForHash().put(noteCommentTotalKey,RedisKeyConstants.FIELD_COMMENT_TOTAL,dbCount);
                long expireTime = 60*60 + RandomUtil.randomInt(4*60*60);
                operations.expire(noteCommentTotalKey, expireTime, TimeUnit.SECONDS);
                return null;
            }
        });
    }

    private void setCommentContent(Map<String, String> commentUuidAndContentMap, CommentDO commentDO, FindCommentItemRspVO oneLevelCommentRspVO) {
        if(CollUtil.isEmpty(commentUuidAndContentMap)) return;
        String content = commentUuidAndContentMap.get(commentDO.getContentUuid());
        if(Objects.isNull(content)) return;
        oneLevelCommentRspVO.setContent(content);

    }

    private void setUserInfo(FindCommentItemRspVO oneLevelCommentRspVO, Map<Long, FindUserByIdRespDTO> userIdAndDTOMap, Long userId) {
        FindUserByIdRespDTO findUserByIdRespDTO = userIdAndDTOMap.get(userId);
        if(Objects.isNull(findUserByIdRespDTO)) return;
        oneLevelCommentRspVO.setAvatar(findUserByIdRespDTO.getAvatar());
        oneLevelCommentRspVO.setNickname(findUserByIdRespDTO.getNickName());
    }

    @Override
    public Response<?> likeComment(LikeCommentReqVO likeCommentReqVO) {

        Long commentId = likeCommentReqVO.getCommentId();

        // 1. 校验被点赞的评论是否存在
        checkCommentIsExist(commentId);
        // 2. 判断目标评论，是否已经被点赞
        //布隆过滤器以user为单位，点赞过一篇笔记就加入布隆过滤器

        Long userId = LoginUserContextHolder.getUserId();
        // 布隆过滤器 Key
        String bloomUserCommentLikeListKey = RedisKeyConstants.buildBloomCommentLikesKey(userId);

        DefaultRedisScript<Long> script = new DefaultRedisScript<>();
        // Lua 脚本路径
        script.setScriptSource(new ResourceScriptSource(new ClassPathResource("/lua/bloom_comment_like_check.lua")));
        // 返回值类型
        script.setResultType(Long.class);
        // 执行 Lua 脚本，拿到返回结果
        Long result = redisTemplate.execute(script, Collections.singletonList(bloomUserCommentLikeListKey), commentId);

        CommentLikeLuaResultEnum commentLikeLuaResultEnum = CommentLikeLuaResultEnum.valueOf(result);

        if (Objects.isNull(commentLikeLuaResultEnum)) {
            throw new BizException(ResponseCodeEnum.PARAM_NOT_VALID);
        }

        switch (commentLikeLuaResultEnum) {
            // Redis 中布隆过滤器不存在
            case NOT_EXIST -> {

                // 从数据库中校验评论是否被点赞，并异步初始化布隆过滤器，设置过期时间
                int count = commentLikeDOMapper.selectCountByUserIdAndCommentId(userId, commentId);
                long expireSeconds = 60*60 + RandomUtil.randomInt(60*60);
                // 目标评论已经被点赞
                if (count > 0) {

                    // 异步初始化布隆过滤器
                    threadPoolTaskExecutor.submit(() ->
                            batchAddCommentLike2BloomAndExpire(userId, expireSeconds, bloomUserCommentLikeListKey));
                    throw new BizException(ResponseCodeEnum.COMMENT_ALREADY_LIKED);

                }
                //若未被点赞

                // 若目标评论未被点赞，查询当前用户是否有点赞其他评论，有则同步初始化布隆过滤器
                batchAddCommentLike2BloomAndExpire(userId, expireSeconds, bloomUserCommentLikeListKey);

                // 添加当前点赞评论 ID 到布隆过滤器中
                // Lua 脚本路径
                script.setScriptSource(new ResourceScriptSource(new ClassPathResource("/lua/bloom_add_comment_like_and_expire.lua")));
                // 返回值类型
                script.setResultType(Long.class);
                redisTemplate.execute(script, Collections.singletonList(bloomUserCommentLikeListKey), commentId, expireSeconds);

            }
            // 目标评论已经被点赞 (可能存在误判，需要进一步确认)
            case COMMENT_LIKED -> {

                int count = commentLikeDOMapper.selectCountByUserIdAndCommentId(userId, commentId);
                if (count > 0) {
                    throw new BizException(ResponseCodeEnum.COMMENT_ALREADY_LIKED);
                }
            }
        }

        //3. 发送 MQ, 异步将评论点赞记录落库

        LikeUnlikeCommentMqDTO likeUnlikeCommentMqDTO = LikeUnlikeCommentMqDTO.builder()
                .userId(userId)
                .commentId(commentId)
                .type(LikeUnlikeCommentTypeEnum.LIKE.getCode()) // 点赞评论
                .createTime(LocalDateTime.now())
                .build();

        // 构建消息对象，并将 DTO 转成 Json 字符串设置到消息体中
        Message<String> message = MessageBuilder.withPayload(JsonUtil.toJsonString(likeUnlikeCommentMqDTO))
                .build();

        // 通过冒号连接, 可让 MQ 发送给主题 Topic 时，携带上标签 Tag
        String destination = MQConstants.TOPIC_COMMENT_LIKE_OR_UNLIKE + ":" + MQConstants.TAG_LIKE;

        // MQ 分区键
        String hashKey = String.valueOf(userId);

        // 异步发送 MQ 消息，提升接口响应速度
        rocketMQTemplate.asyncSendOrderly(destination, message, hashKey, new SendCallback() {
            @Override
            public void onSuccess(SendResult sendResult) {
                log.info("==> 【评论点赞】MQ 发送成功，SendResult: {}", sendResult);
            }

            @Override
            public void onException(Throwable throwable) {
                log.error("==> 【评论点赞】MQ 发送异常: ", throwable);
            }
        });

        return Response.success();
    }
    /**
     * 初始化评论点赞布隆过滤器
     * @param userId
     * @param expireSeconds
     * @param bloomUserCommentLikeListKey
     * @return
     */
    private void batchAddCommentLike2BloomAndExpire(Long userId, long expireSeconds, String bloomUserCommentLikeListKey) {
        try {
            // 查询该用户点赞的所有评论
            List<CommentLikeDO> commentLikeDOS = commentLikeDOMapper.selectByUserId(userId);

            // 若不为空，批量添加到布隆过滤器中
            if (CollUtil.isNotEmpty(commentLikeDOS)) {
                DefaultRedisScript<Long> script = new DefaultRedisScript<>();
                // Lua 脚本路径
                script.setScriptSource(new ResourceScriptSource(new ClassPathResource("/lua/bloom_batch_add_comment_like_and_expire.lua")));
                // 返回值类型
                script.setResultType(Long.class);

                // 构建 Lua 参数
                List<Object> luaArgs = Lists.newArrayList();
                commentLikeDOS.forEach(commentLikeDO ->
                        luaArgs.add(commentLikeDO.getCommentId())); // 将每个点赞的评论 ID 传入
                luaArgs.add(expireSeconds);  // 最后一个参数是过期时间（秒）
                redisTemplate.execute(script, Collections.singletonList(bloomUserCommentLikeListKey), luaArgs.toArray());
            }
        } catch (Exception e) {
            log.error("## 异步初始化【评论点赞】布隆过滤器异常: ", e);
        }
    }


    private void checkCommentIsExist(Long commentId) {

        String commentJson = LOCAL_CACHE.getIfPresent(commentId);
        if(StringUtils.isBlank(commentJson))
        {
            // 再从 Redis 中校验
            String commentDetailRedisKey = RedisKeyConstants.buildCommentDetailKey(commentId);

            boolean hasKey = redisTemplate.hasKey(commentDetailRedisKey);

            // 若 Redis 中也不存在
            if (!hasKey) {
                // 从数据库中校验
                CommentDO commentDO = commentDOMapper.selectByPrimaryKey(commentId);

                // 若数据库中，该评论也不存在，抛出业务异常
                if (Objects.isNull(commentDO)) {
                    throw new BizException(ResponseCodeEnum.COMMENT_NOT_FOUND);
                }
            }
        }

    }


    /**
     * 取消评论点赞
     *
     * @param unLikeCommentReqVO
     * @return
     */
    @Override
    public Response<?> unlikeComment(UnLikeCommentReqVO unLikeCommentReqVO) {
        // 被取消点赞的评论 ID
        Long commentId = unLikeCommentReqVO.getCommentId();

        // 1. 校验评论是否存在
        checkCommentIsExist(commentId);

        //2. 校验评论是否被点赞过

        // 当前登录用户ID
        Long userId = LoginUserContextHolder.getUserId();
        // 布隆过滤器 Key
        String bloomUserCommentLikeListKey = RedisKeyConstants.buildBloomCommentLikesKey(userId);
        DefaultRedisScript<Long> script = new DefaultRedisScript<>();
        // Lua 脚本路径
        script.setScriptSource(new ResourceScriptSource(new ClassPathResource("/lua/bloom_comment_unlike_check.lua")));
        // 返回值类型
        script.setResultType(Long.class);

        // 执行 Lua 脚本，拿到返回结果
        Long result = redisTemplate.execute(script, Collections.singletonList(bloomUserCommentLikeListKey), commentId);

        CommentUnlikeLuaResultEnum commentUnlikeLuaResultEnum = CommentUnlikeLuaResultEnum.valueOf(result);

        if (Objects.isNull(commentUnlikeLuaResultEnum)) {
            throw new BizException(ResponseCodeEnum.PARAM_NOT_VALID);
        }

        switch (commentUnlikeLuaResultEnum) {
            // 布隆过滤器不存在
            case NOT_EXIST -> {
                // 异步初始化布隆过滤器
                threadPoolTaskExecutor.submit(() -> {
                    // 保底1小时+随机秒数
                    long expireSeconds = 60*60 + RandomUtil.randomInt(60*60);
                    batchAddCommentLike2BloomAndExpire(userId, expireSeconds, bloomUserCommentLikeListKey);
                });

                // 从数据库中校验评论是否被点赞
                int count = commentLikeDOMapper.selectCountByUserIdAndCommentId(userId, commentId);

                // 未点赞，无法取消点赞操作，抛出业务异常
                if (count == 0) throw new BizException(ResponseCodeEnum.COMMENT_NOT_LIKED);
            }
            // 布隆过滤器校验目标评论未被点赞（判断绝对正确）
            case COMMENT_NOT_LIKED -> throw new BizException(ResponseCodeEnum.COMMENT_NOT_LIKED);
        }

        // TODO: 3. 发送顺序 MQ，删除评论点赞记录
        LikeUnlikeCommentMqDTO likeUnlikeCommentMqDTO = LikeUnlikeCommentMqDTO.builder()
                .userId(userId)
                .commentId(commentId)
                .type(LikeUnlikeCommentTypeEnum.UNLIKE.getCode()) // 取消点赞评论
                .createTime(LocalDateTime.now())
                .build();

        // 构建消息对象，并将 DTO 转成 Json 字符串设置到消息体中
        Message<String> message = MessageBuilder.withPayload(JsonUtil.toJsonString(likeUnlikeCommentMqDTO))
                .build();

        // 通过冒号连接, 可让 MQ 发送给主题 Topic 时，携带上标签 Tag
        String destination = MQConstants.TOPIC_COMMENT_LIKE_OR_UNLIKE + ":" + MQConstants.TAG_UNLIKE;

        // MQ 分区键
        String hashKey = String.valueOf(userId);

        // 异步发送 MQ 顺序消息，提升接口响应速度
        rocketMQTemplate.asyncSendOrderly(destination, message, hashKey, new SendCallback() {
            @Override
            public void onSuccess(SendResult sendResult) {
                log.info("==> 【评论取消点赞】MQ 发送成功，SendResult: {}", sendResult);
            }

            @Override
            public void onException(Throwable throwable) {
                log.error("==> 【评论取消点赞】MQ 发送异常: ", throwable);
            }
        });

        return Response.success();
    }
}
