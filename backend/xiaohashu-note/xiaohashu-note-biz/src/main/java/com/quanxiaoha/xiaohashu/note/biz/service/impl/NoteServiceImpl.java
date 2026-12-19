package com.quanxiaoha.xiaohashu.note.biz.service.impl;


import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.RandomUtil;
import com.alibaba.nacos.shaded.com.google.common.base.Preconditions;


import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.quanxiaoha.framework.biz.context.holder.LoginUserContextHolder;
import com.quanxiaoha.framework.common.enums.StatusEnum;
import com.quanxiaoha.framework.common.exception.BizException;
import com.quanxiaoha.framework.common.response.Response;
import com.quanxiaoha.framework.common.util.DateUtil;
import com.quanxiaoha.framework.common.util.JsonUtil;

import com.quanxiaoha.xiaohashu.note.biz.constant.MQConstants;
import com.quanxiaoha.xiaohashu.note.biz.constant.RedisKeyConstants;
import com.quanxiaoha.xiaohashu.note.biz.domain.dataobject.NoteCollectionDO;
import com.quanxiaoha.xiaohashu.note.biz.domain.dataobject.NoteDO;
import com.quanxiaoha.xiaohashu.note.biz.domain.dataobject.NoteLikeDO;
import com.quanxiaoha.xiaohashu.note.biz.domain.mapper.NoteCollectionDOMapper;
import com.quanxiaoha.xiaohashu.note.biz.domain.mapper.NoteDOMapper;
import com.quanxiaoha.xiaohashu.note.biz.domain.mapper.NoteLikeDOMapper;
import com.quanxiaoha.xiaohashu.note.biz.domain.mapper.TopicDOMapper;
import com.quanxiaoha.xiaohashu.note.biz.enums.*;
import com.quanxiaoha.xiaohashu.note.biz.model.dto.CollectUnCollectNoteMqDTO;
import com.quanxiaoha.xiaohashu.note.biz.model.dto.LikeAndUnLikeNoteMqDTO;
import com.quanxiaoha.xiaohashu.note.biz.model.dto.NoteOperateMqDTO;
import com.quanxiaoha.xiaohashu.note.biz.model.vo.*;
import com.quanxiaoha.xiaohashu.note.biz.rpc.DistributedIdGeneratorRpcService;
import com.quanxiaoha.xiaohashu.note.biz.rpc.KeyValueRpcService;
import com.quanxiaoha.xiaohashu.note.biz.rpc.UserRPCService;
import com.quanxiaoha.xiaohashu.note.biz.service.NoteService;

import com.quanxiaoha.xiaohashu.user.dto.resp.FindUserByIdRespDTO;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.rocketmq.client.producer.SendCallback;
import org.apache.rocketmq.client.producer.SendResult;

import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;


import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.scripting.support.ResourceScriptSource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;
import org.springframework.core.io.ClassPathResource;


@Slf4j
@Service
public class NoteServiceImpl implements NoteService {


    @Resource
    private DistributedIdGeneratorRpcService idGeneratorRpcService;

    @Resource
    private KeyValueRpcService keyValueRpcService;

    @Resource
    private TopicDOMapper topicDOMapper;

    @Resource
    private NoteDOMapper noteDOMapper;
    @Autowired
    private UserRPCService userRPCService;

    @Resource
    private RedisTemplate<String,String> redisTemplate;

    @Resource(name = "taskExecutor")
    private ThreadPoolTaskExecutor taskExecutor;

    @Resource
    private RocketMQTemplate rocketMQTemplate;

    @Resource
    private NoteLikeDOMapper noteLikeDOMapper;

    @Resource
    NoteCollectionDOMapper noteCollectionDOMapper;

    @Transactional(rollbackFor = Exception.class)
    @Override
    public Response<?> publishNote(PublishNoteReqVO publishNoteReqVO) {

        //获取类型，如果不是有效类型，就抛出异常
        Integer type = publishNoteReqVO.getType();

        NoteTypeEnum typeEnum = NoteTypeEnum.valueOf(type);
        if(Objects.isNull(typeEnum))
        {
            return Response.fail(ResponseCodeEnum.PARAM_NOT_VALID.getErrorCode(),"错误的笔记类型！");
        }

        //根据类型不同进行处理：
        String imgStr = null;
        String videoUri = null;
        Boolean isContentEmpty = true;

        switch (typeEnum)
        {
            case IMAGE_TEXT:
            {
                List<String> imgsList = publishNoteReqVO.getImgUris();
                Preconditions.checkArgument(!CollectionUtils.isEmpty(imgsList),"笔记图片为空！");
                Preconditions.checkArgument(imgsList.size()<=8,"笔记图片数不能大于8！");

                //图片数组要转成 , 分隔的字符串
                imgStr = StringUtils.join(imgsList,",");

                break;
            }
            case VIDEO:
            {
                //如果是视频，视频uri不能为空
                videoUri = publishNoteReqVO.getVideoUri();
                Preconditions.checkArgument(!StringUtils.isBlank(videoUri),"视频不能为空！");
                break;
            }
            default:
            {
                return Response.fail(ResponseCodeEnum.PARAM_NOT_VALID.getErrorCode(),"错误的笔记类型！");
            }
        }

        //处理完成后，生成笔记内容的uuid，然后如果笔记内容不为空，就存入kv
        String snowflakeId = idGeneratorRpcService.getSnowflakeId();
        String contentUuid = null;
        String content;
        if(!(isContentEmpty = StringUtils.isBlank(content = publishNoteReqVO.getContent())))
        {
            contentUuid = UUID.randomUUID().toString();
            Preconditions.checkArgument(keyValueRpcService.saveNoteContent(contentUuid, content),"笔记加入KV存储失败！");
        }
        //如果笔记有关联topic，查询对应的topic name并构造笔记DO，入库

        String topicName = null;
        Long topicId = null;
        if(!Objects.isNull(topicId = publishNoteReqVO.getTopicId()))
        {
            topicName = topicDOMapper.selectTopicNameById(topicId);
        }

        NoteDO noteDO = NoteDO.builder()
                .id(Long.valueOf(snowflakeId))
                .contentUuid(contentUuid)
                .isContentEmpty(isContentEmpty)
                .title(publishNoteReqVO.getTitle())
                .createTime(LocalDateTime.now())
                .updateTime(LocalDateTime.now())
                .creatorId(LoginUserContextHolder.getUserId())
                .isTop(false)
                .imgUris(imgStr)
                .videoUri(videoUri)
                .status(StatusEnum.ENABLE.getValue())
                .topicId(topicId)
                .topicName(topicName)
                .type(publishNoteReqVO.getType())
                .visible(NoteVisibleEnum.PUBLIC.getCode())
                .build();

        try{
            noteDOMapper.insert(noteDO);
        }
        catch (Exception e)
        {
            // RPC: 笔记保存失败，则删除笔记内容
            log.error("==> 笔记存储失败", e);
            if(!isContentEmpty) keyValueRpcService.deleteNoteContent(contentUuid);
            return Response.fail(ResponseCodeEnum.SYSTEM_ERROR.getErrorCode(), "发布失败，请稍后重试");
        }

        NoteOperateMqDTO n = NoteOperateMqDTO.builder()
                .noteId(noteDO.getId())
                .creatorId(noteDO.getCreatorId()).type(NoteOperateEnum.PUBLISH.getCode())
                .build();

        Message<String> message = MessageBuilder.withPayload(JsonUtil.toJsonString(n)).build();

        String destination = MQConstants.TOPIC_NOTE_OPERATE+":"+MQConstants.TAG_PUBLISH_NOTE;
        rocketMQTemplate.asyncSend(destination, message, new SendCallback() {
            @Override
            public void onSuccess(SendResult sendResult) {
                log.info("==> 【笔记发布】MQ 发送成功，SendResult: {}", sendResult);
            }

            @Override
            public void onException(Throwable throwable) {
                log.error("==> 【笔记发布】MQ 发送异常: ", throwable);
            }
        });


        return Response.success();
    }




    private static final Cache<Long,String> LOCAL_CACHE = Caffeine.newBuilder()
            .initialCapacity(10000)
            .maximumSize(10000)
            .expireAfterWrite(1,TimeUnit.HOURS)
            .build();



    @Override
    public Response<FindNoteDetailRespVO> findNoteDetailById(FindNoteDetailReqVO findNoteDetailReqVO) {

        Long currentUserId = LoginUserContextHolder.getUserId();
        Long noteId = findNoteDetailReqVO.getId();
        //本地缓存
        String findNoteDetailRspVOStrLocalCache = LOCAL_CACHE.getIfPresent(noteId);
        if(StringUtils.isNotBlank(findNoteDetailRspVOStrLocalCache))
        {
            FindNoteDetailRespVO vo = JsonUtil.parseObjects(findNoteDetailRspVOStrLocalCache,FindNoteDetailRespVO.class);
            if(Objects.nonNull(vo))
            {
                checkVisibility(vo.getVisible(),currentUserId,vo.getCreatorId());
                return Response.success(vo);
            }

        }

        String noteDetailRedisKey = RedisKeyConstants.buildNoteDetailKey(noteId);
        //redis里面查出来了就写本地缓存
        String noteDetailJsonStr = redisTemplate.opsForValue().get(noteDetailRedisKey);
        if(StringUtils.isNotBlank(noteDetailJsonStr))
        {
            FindNoteDetailRespVO findNoteDetailRespVO = JsonUtil.parseObjects(noteDetailJsonStr, FindNoteDetailRespVO.class);
            if(Objects.nonNull(findNoteDetailRespVO))
            {
                checkVisibility(findNoteDetailRespVO.getVisible(),currentUserId,findNoteDetailRespVO.getCreatorId());
            }
            LOCAL_CACHE.put(noteId,
                    Objects.isNull(findNoteDetailRespVO) ? "null" : JsonUtil.toJsonString(findNoteDetailRespVO));
            return Response.success(findNoteDetailRespVO);
        }
        //如果没有，就查库
        NoteDO noteDO = noteDOMapper.selectByPrimaryKey(noteId);

        if(Objects.isNull(noteDO))
        {
            Integer rs = RandomUtil.randomInt(60);
            taskExecutor.submit(()->{
                redisTemplate.opsForValue().set(noteDetailRedisKey,"null",rs, TimeUnit.SECONDS);
            });
            throw new BizException(ResponseCodeEnum.NOTE_NOT_FOUND);
        }
        Integer visible = noteDO.getVisible();
        Long creatorId = noteDO.getCreatorId();
        checkVisibility(visible,currentUserId,creatorId);


        //异步调用user服务
        CompletableFuture<FindUserByIdRespDTO> userResultFuture = CompletableFuture.supplyAsync(()->
            userRPCService.findUserById(creatorId),taskExecutor);
        //异步调用kv服务
        CompletableFuture<String> contentResultFuture = CompletableFuture.completedFuture(null);
        if(Objects.equals(noteDO.getIsContentEmpty(),Boolean.FALSE))
        {
            contentResultFuture = CompletableFuture
                    .supplyAsync(()->keyValueRpcService.findNoteContent(noteDO.getContentUuid()),taskExecutor);
        }

        CompletableFuture<String> finalContentResultFuture = contentResultFuture;
        CompletableFuture<FindNoteDetailRespVO> resultFuture = CompletableFuture
                .allOf(finalContentResultFuture,userResultFuture)
                .thenApply(s->{
                    FindUserByIdRespDTO findUserByIdRespDTO = userResultFuture.join();
                    String content = finalContentResultFuture.join();

                    Integer noteType = noteDO.getType();
                    String imgStr = noteDO.getImgUris();
                    List<String> imgUris = null;
                    if (Objects.equals(noteType,NoteTypeEnum.IMAGE_TEXT.getCode())
                            && StringUtils.isNotBlank(imgStr))
                    {
                        imgUris = List.of(imgStr.split(","));
                    }

                    return FindNoteDetailRespVO.builder()
                            .avatar(findUserByIdRespDTO.getAvatar())
                            .content(content)
                            .id(noteDO.getId())
                            .creatorName(findUserByIdRespDTO.getNickName())
                            .creatorId(findUserByIdRespDTO.getId())
                            .imgUris(imgUris)
                            .title(noteDO.getTitle())
                            .topicId(noteDO.getTopicId())
                            .topicName(noteDO.getTopicName())
                            .type(noteDO.getType())
                            .updateTime(noteDO.getUpdateTime())
                            .videoUri(noteDO.getVideoUri())
                            .visible(noteDO.getVisible())
                            .build();
                });

        FindNoteDetailRespVO vo;
        try {
            vo = resultFuture.join();
        } catch (CompletionException e) {
            Throwable root = e.getCause();
            // 如果异步里本来就抛 BizException，原样抛出
            if (root instanceof BizException) throw (BizException) root;
            // 其他异常统一包装
            throw new BizException(ResponseCodeEnum.SYSTEM_ERROR);
        }
        //查库不写本地缓存，如果写了的话，本地缓存也得延迟双删才行
        taskExecutor.submit(()->{
            long expireSeconds = 60*60*24 + RandomUtil.randomInt(60*60*24);
            redisTemplate.opsForValue().set(noteDetailRedisKey,JsonUtil.toJsonString(vo),
                    expireSeconds,TimeUnit.SECONDS);
        });
        return Response.success(vo);

    }

    private void checkVisibility(Integer visible, Long currentUserId, Long creatorId) {
        if(Objects.equals(visible,NoteVisibleEnum.PUBLIC.getCode())
                ||Objects.equals(visible,NoteVisibleEnum.PRIVATE.getCode())
                    &&Objects.equals(currentUserId,creatorId))
        {
           return;
        }
        throw new BizException(ResponseCodeEnum.NOTE_PRIVATE);
    }

    /**
     * 更新笔记
     * @param updateNoteReqVO
     * @return
     */
    @Transactional(rollbackFor = Exception.class)
    @Override
    public Response<?> updateNote(UpdateNoteReqVO updateNoteReqVO) {
        Long noteId = updateNoteReqVO.getId();
        Long userId = LoginUserContextHolder.getUserId();

        Integer type = updateNoteReqVO.getType();
        NoteTypeEnum noteTypeEnum = NoteTypeEnum.valueOf(type);

        if(Objects.isNull(noteTypeEnum))
        {
            throw new BizException(ResponseCodeEnum.NOTE_TYPE_ERROR);
        }
        NoteDO n = noteDOMapper.selectByPrimaryKey(noteId);
        if(Objects.isNull(n))
        {
            throw new BizException(ResponseCodeEnum.NOTE_NOT_FOUND);
        }
        if(!Objects.equals(userId,n.getCreatorId()))
        {
            throw new BizException(ResponseCodeEnum.NOTE_CANT_OPERATE);
        }

        String imgUris = null;
        String videoUri = null;
        switch (noteTypeEnum)
        {
            case IMAGE_TEXT: {
                List<String> imgStrList = updateNoteReqVO.getImgUris();
                Preconditions.checkArgument(!CollectionUtils.isEmpty(imgStrList),"图文笔记至少包含一张图片");
                Preconditions.checkArgument(imgStrList.size()<=8,"图片上限八张");
                imgUris = StringUtils.join(imgStrList,",");
                break;
            }
            case VIDEO:{
                videoUri = updateNoteReqVO.getVideoUri();
                // 校验视频链接是否为空
                Preconditions.checkArgument(StringUtils.isNotBlank(videoUri), "笔记视频不能为空");
                break;
            }
            default:
            {
                throw new BizException(ResponseCodeEnum.NOTE_TYPE_ERROR);
            }

        }

        Long topicId = updateNoteReqVO.getTopicId();
        String topicName = null;
        if(Objects.nonNull(topicId))
        {
            topicName = topicDOMapper.selectTopicNameById(topicId);
            if(StringUtils.isBlank(topicName))
            {
                throw new BizException(ResponseCodeEnum.TOPIC_NOT_FOUND);
            }
        }
        String content = updateNoteReqVO.getContent();
        String noteRedisKey = RedisKeyConstants.buildNoteDetailKey(noteId);
        //删redis缓存
        redisTemplate.delete(noteRedisKey);
        NoteDO noteDO = NoteDO.builder()
                .id(noteId)
                .isContentEmpty(StringUtils.isBlank(content))
                .imgUris(imgUris)
                .title(updateNoteReqVO.getTitle())
                .topicId(updateNoteReqVO.getTopicId())
                .topicName(topicName)
                .type(type)
                .updateTime(LocalDateTime.now())
                .videoUri(videoUri)
                .build();

        //update数据库
        noteDOMapper.updateByPrimaryKey(noteDO);





        //redis采用延迟双删策略，写库之后的删除用mq异步删除。
//        redisTemplate.delete(noteRedisKey);

        Message<String> message = MessageBuilder.withPayload(String.valueOf(noteId)).build();
        rocketMQTemplate.asyncSend(MQConstants.TOPIC_DELAY_DELETE_NOTE_REDIS_CACHE, message,
                new SendCallback() {
                    @Override
                    public void onSuccess(SendResult sendResult) {
                        log.info("## 延时删除 Redis 笔记缓存消息发送成功...");
                    }

                    @Override
                    public void onException(Throwable e) {
                        log.error("## 延时删除 Redis 笔记缓存消息发送失败...", e);
                    }
                },
                3000, // 超时时间(毫秒)
                1 // 延迟级别，1 表示延时 1s
        );

        //此处原本是删除本地缓存，但是在多实例情况下会出现缓存不一致的情况，改成mq发送删除信息
//        LOCAL_CACHE.invalidate(noteId);
        //同步发送信息
        rocketMQTemplate.syncSend(MQConstants.TOPIC_DELETE_NOTE_LOCAL_CACHE,noteId);


        NoteDO newNote = noteDOMapper.selectByPrimaryKey(noteId);
        String contentUuid = newNote.getContentUuid();

        boolean isUpdateContentSuccess = false;
        if(StringUtils.isBlank(content))
        {
            isUpdateContentSuccess = keyValueRpcService.deleteNoteContent(contentUuid);

        }else {

            contentUuid = StringUtils.isBlank(contentUuid)?UUID.randomUUID().toString():contentUuid;
            isUpdateContentSuccess = keyValueRpcService.saveNoteContent(contentUuid,content);
        }

        // 如果更新失败，抛出业务异常，回滚事务
        if (!isUpdateContentSuccess) {
            throw new BizException(ResponseCodeEnum.NOTE_UPDATE_FAIL);
        }

        return Response.success();
    }

    @Override
    public void deleteLocalNoteCache(Long noteId) {
        LOCAL_CACHE.invalidate(noteId);
    }

    /**
     * 删除笔记业务，这里对缓存采用了延迟双删
     * @param deleteNoteReqVO
     * @return
     */
    @Override
    public Response<?> deleteNote(DeleteNoteReqVO deleteNoteReqVO) {

        Long noteId = deleteNoteReqVO.getId();
        Long userId = LoginUserContextHolder.getUserId();

        NoteDO n = noteDOMapper.selectByPrimaryKey(noteId);
        if(Objects.isNull(n))
        {
            throw new BizException(ResponseCodeEnum.NOTE_NOT_FOUND);
        }
        if(!Objects.equals(userId,n.getCreatorId()))
        {
            throw new BizException(ResponseCodeEnum.NOTE_CANT_OPERATE);
        }


        //删数据库
        int count = noteDOMapper.deleteByPrimaryKey(noteId);
        if(count == 0)
        {
            throw new BizException(ResponseCodeEnum.NOTE_NOT_FOUND);
        }
        //这里删一次
        redisTemplate.delete(RedisKeyConstants.buildNoteDetailKey(noteId));
        //然后发一条延迟消息，延迟再删
        rocketMQTemplate.syncSend(MQConstants.TOPIC_DELETE_NOTE_LOCAL_CACHE,noteId);
        log.info("====> MQ：删除笔记本地缓存发送成功...");

        String destination = MQConstants.TOPIC_NOTE_OPERATE+":"+MQConstants.TAG_DELETE_NOTE;
        NoteOperateMqDTO dto = NoteOperateMqDTO.builder()
                .noteId(noteId)
                .creatorId(userId).type(NoteOperateEnum.DELETE.getCode()).build();
        Message<String> message = MessageBuilder.withPayload(JsonUtil.toJsonString(dto)).build();
        rocketMQTemplate.asyncSend(destination, message, new SendCallback() {
            @Override
            public void onSuccess(SendResult sendResult) {
                log.info("==> 【笔记删除】MQ 发送成功，SendResult: {}", sendResult);
            }

            @Override
            public void onException(Throwable throwable) {
                log.error("==> 【笔记删除】MQ 发送异常: ", throwable);
            }
        });




        return Response.success();
    }

    @Override
    public Response<?> visibleOnlyMe(UpdateNoteVisibleOnlyMeReqVO updateNoteVisibleOnlyMeReqVO) {

        Long userId = LoginUserContextHolder.getUserId();
        Long noteId = updateNoteVisibleOnlyMeReqVO.getId();

        NoteDO n = noteDOMapper.selectByPrimaryKey(noteId);
        if(Objects.isNull(n))
        {
            throw new BizException(ResponseCodeEnum.NOTE_NOT_FOUND);
        }
        if(!Objects.equals(userId,n.getCreatorId()))
        {
            throw new BizException(ResponseCodeEnum.NOTE_CANT_OPERATE);
        }


        NoteDO noteDO = NoteDO.builder()
                .id(noteId)
                .visible(NoteVisibleEnum.PRIVATE.getCode())
                .creatorId(userId)
                .updateTime(LocalDateTime.now()).build();
        int count = noteDOMapper.updateVisibleOnlyMe(noteDO);
        if(count == 0)
        {
            throw new BizException(ResponseCodeEnum.NOTE_CANT_VISIBLE_ONLY_ME);
        }

        redisTemplate.delete(RedisKeyConstants.buildNoteDetailKey(noteId));
        rocketMQTemplate.syncSend(MQConstants.TOPIC_DELETE_NOTE_LOCAL_CACHE,noteId);
        log.info("====> MQ：删除笔记本地缓存发送成功...");
        return Response.success();
    }

    @Override
    public Response<?> setNoteTop(TopNoteReqVO topNoteReqVO) {
        Long noteId = topNoteReqVO.getId();
        Long userId = LoginUserContextHolder.getUserId();
        NoteDO noteDO = NoteDO.builder().creatorId(userId).id(noteId)
                .isTop(topNoteReqVO.getIsTop()).updateTime(LocalDateTime.now()).build();

        int count = noteDOMapper.updateNoteTop(noteDO);
        if(count == 0)
        {
            throw new BizException(ResponseCodeEnum.NOTE_CANT_OPERATE);
        }
        // 删除 Redis 缓存
        String noteDetailRedisKey = RedisKeyConstants.buildNoteDetailKey(noteId);
        redisTemplate.delete(noteDetailRedisKey);

        // 同步发送广播模式 MQ，将所有实例中的本地缓存都删除掉
        rocketMQTemplate.syncSend(MQConstants.TOPIC_DELETE_NOTE_LOCAL_CACHE, noteId);
        log.info("====> MQ：删除笔记本地缓存发送成功...");

        return Response.success();
    }

    @Override
    public Response<?> likeNote(LikeNoteReqVO likeNoteReqVO) {

        Long userId = LoginUserContextHolder.getUserId();
        Long noteId = likeNoteReqVO.getId();
        //判断笔记是否存在
//        checkNoteExist(noteId);
        Long creatorId = checkNoteExistAndGetCreatorId(noteId);

        //判断是否点赞过笔记
        String bloomKey = RedisKeyConstants.buildBloomUserNoteLikeListKey(userId);
        DefaultRedisScript<Long> script = new DefaultRedisScript<>();
        script.setScriptSource(new ResourceScriptSource(new ClassPathResource("/lua/bloom_note_like_check.lua")));//布隆过滤器检查的监本
        script.setResultType(Long.class);
        // 执行 Lua 脚本，拿到返回结果
        Long result = redisTemplate.execute(script, Collections.singletonList(bloomKey), noteId);
        NoteLikeLuaResultEnum resultEnum = NoteLikeLuaResultEnum.valueOf(result);

        if(Objects.isNull(resultEnum)) {
            throw new RuntimeException("错误的枚举类型");
        }

        switch (resultEnum) {
            //布隆过滤器不存在的情况：重建布隆过滤器
            case NOT_EXIST ->
            {
                //布隆过滤器不存在，应当在数据库中查是否有点赞记录，并且重建布隆过滤器
                int count = noteLikeDOMapper.selectCountUserLikeNote(userId, noteId);
                // 保底1天+随机秒数
                long expireSeconds = 60*60*24 + RandomUtil.randomInt(60*60*24);
                //这里查出来已经点赞过了
                if(count>0)
                {
                    //没有布隆过滤器，却有数据库记录，异步重建！
                    taskExecutor.submit(()->{
                        try{
                            batchAddNoteLike2BloomAndExpire(userId,expireSeconds,bloomKey);
                        }catch (Exception e)
                        {
                            log.error("## 异步初始化布隆过滤器异常: ", e);
                        }
                    });

                    throw new BizException(ResponseCodeEnum.NOTE_ALREADY_LIKED);
                }

                //调用脚本，重建布隆过滤器，并添加此次点赞数据

                script.setScriptSource(new ResourceScriptSource(
                        new ClassPathResource("lua/bloom_add_note_like_and_expire.lua")));//重建布隆过滤器的脚本
                script.setResultType(Long.class);
                redisTemplate.execute(script,Collections.singletonList(bloomKey),noteId,expireSeconds);
                //但是count == 0的情况并不意味着没有点赞，因此也应当查库重建布隆过滤器
                batchAddNoteLike2BloomAndExpire(userId,expireSeconds,bloomKey);
                break;
            }
            //布隆过滤器认为已经点赞：但是此时可能误判，不能直接抛出异常
            case NOTE_LIKED ->
            {
                //这里需要解决误判
                //先从响应的zset里找
                String zSetKey = RedisKeyConstants.buildUserNoteLikesKey(userId);
                Double score = redisTemplate.opsForZSet().score(zSetKey,noteId);
                if(Objects.nonNull(score))
                {
                    //说明redis里有了
                    throw new BizException(ResponseCodeEnum.NOTE_ALREADY_LIKED);
                }
                //没有还得苦兮兮查库
                int count = noteLikeDOMapper.selectCountUserLikeNote(userId, noteId);
                if(count>0)
                {
//                    这里还是得重建zset
                    asynInitUserNoteLikeZSet(userId,noteId);
                    throw new BizException(ResponseCodeEnum.NOTE_ALREADY_LIKED);
                }
                break;
            }

        }

        //没有点赞才开始点赞的业务
        //更新redis点赞列表Zset：这里采用的策略是先变更Zset再写库，DB作为最终存储
        String zSetKey = RedisKeyConstants.buildUserNoteLikesKey(userId);

        script.setScriptSource(new ResourceScriptSource
                (new ClassPathResource("lua/note_like_check_and_update_zset.lua")));//检查并更新zset的脚本
        script.setResultType(Long.class);
        long expireSeconds = 60*60*24 + RandomUtil.randomInt(60*60*24);
        result = redisTemplate.execute(script, Collections.singletonList(zSetKey), noteId, expireSeconds);

        //
        //如果zset不存在，要重新初始化
        if(Objects.equals(result,NoteLikeLuaResultEnum.NOT_EXIST.getCode()))
        {
            //初始化zset
            //先从数据库中查出用户最近的点赞记录，然后整理成Object数组然后调用脚本塞到redis里

            script.setScriptSource(new ResourceScriptSource
                    (new ClassPathResource("lua/batch_add_note_like_zset_and_expire.lua")));//重建zset的脚本
            script.setResultType(Long.class);

            //从数据库批量查找数据并构造乱args
            List<NoteLikeDO> noteLikeDOS = noteLikeDOMapper.selectLikedByUserIdAndLimit(userId, 100);
            List<Object> luaArgs = buildUserNoteLikeZsetArgsList(noteLikeDOS);
            //最后设置过期时间,执行脚本
            addNewNoteLike2LuaArgs(luaArgs,noteId);
            addExpireTime2LuaArgs(luaArgs);
            String k = RedisKeyConstants.buildUserNoteLikesKey(userId);
            redisTemplate.execute(script,Collections.singletonList(k),luaArgs.toArray());
        }


        //发送MQ落库
        LikeAndUnLikeNoteMqDTO dto = LikeAndUnLikeNoteMqDTO
                .builder()
                .noteId(noteId)
                .createTime(LocalDateTime.now())
                .userId(userId)
                .noteCreatorId(creatorId)
                .type(LikeUnlikeTypeEnum.LIKE.getCode()).build();

        Message<String> message = MessageBuilder.withPayload(JsonUtil.toJsonString(dto)).build();
        String destination = MQConstants.TOPIC_LIKE_OR_UNLIKE+":"+MQConstants.TAG_LIKE;
        rocketMQTemplate.asyncSend(destination, message, new SendCallback() {
            @Override
            public void onSuccess(SendResult sendResult) {
                log.info("==> 【笔记点赞】MQ 发送成功，SendResult: {}", sendResult);
            }

            @Override
            public void onException(Throwable throwable) {
                log.error("==> 【笔记点赞】MQ 发送异常: ", throwable);
            }
        });
        return Response.success();
    }

    private void addExpireTime2LuaArgs(List<Object> luaArgs) {
        long expireSeconds = 60*60*24 + RandomUtil.randomInt(60*60*24);
        luaArgs.add(expireSeconds);
    }

    private void addNewNoteLike2LuaArgs(List<Object> luaArgs, Long noteId) {
        luaArgs.add(DateUtil.LocalDateTime2Timestamp(LocalDateTime.now()));
        luaArgs.add(noteId);
    }

    private List<Object> buildUserNoteLikeZsetArgsList(List<NoteLikeDO> noteLikeDOS) {
        List<Object> luaArgs = new ArrayList<>();
        if(CollUtil.isNotEmpty(noteLikeDOS))
        {
            for (NoteLikeDO n : noteLikeDOS) {
                luaArgs.add(DateUtil.LocalDateTime2Timestamp(n.getCreateTime()));
                luaArgs.add(n.getNoteId());
            }
        }
        return luaArgs;
    }


    private void asynInitUserNoteLikeZSet(Long userId, Long noteId) {

        //异步执行
        taskExecutor.submit(()->{
            String k = RedisKeyConstants.buildUserNoteLikesKey(userId);
            boolean hasKey = redisTemplate.hasKey(k);
            //zSet已存在就不重建
            if(hasKey) return;

            DefaultRedisScript<Long> script = new DefaultRedisScript<>();
            script.setScriptSource(new ResourceScriptSource
                    (new ClassPathResource("lua/batch_add_note_like_zset_and_expire.lua")));//重建zSet的脚本
            script.setResultType(Long.class);

            //查库并重建zset
            List<NoteLikeDO> noteLikeDOS = noteLikeDOMapper.selectLikedByUserIdAndLimit(userId, 100);
            List<Object> luaArgs = buildUserNoteLikeZsetArgsList(noteLikeDOS);
//            addNewNoteLike2LuaArgs(luaArgs,noteId);
            addExpireTime2LuaArgs(luaArgs);
            redisTemplate.execute(script,Collections.singletonList(k),luaArgs.toArray());
        });



    }

    /**
     * 重建布隆过滤器，将用户数据库中所有的点赞记录查出并加到布隆过滤器中
     * @param userId
     * @param expireSeconds
     * @param bloomKey
     */

    private void batchAddNoteLike2BloomAndExpire(Long userId, long expireSeconds, String bloomKey) {

        List<NoteLikeDO> noteLikeDOS = noteLikeDOMapper.selectNoteIdByUserId(userId);
        Object[] args = new Object[noteLikeDOS.size()+1];
        int i = 0;
        for (NoteLikeDO n : noteLikeDOS) {
            args[i++] = n.getNoteId();
        }
        args[i] = expireSeconds;
        DefaultRedisScript<Long> script = new DefaultRedisScript<>();
        // Lua 脚本路径
        script.setScriptSource(new ResourceScriptSource(new ClassPathResource("/lua/bloom_batch_add_note_like_and_expire.lua")));
        // 返回值类型
        script.setResultType(Long.class);
        redisTemplate.execute(script, Collections.singletonList(bloomKey), args);

    }

    /**
     * 检查笔记是否存在，并返回作者Id;数据库不存在则抛出异常
     * @param noteId
     * @return
     */
    private Long checkNoteExistAndGetCreatorId(Long noteId)
    {
        String s = LOCAL_CACHE.getIfPresent(noteId);

        FindNoteDetailRespVO findNoteDetailRespVO = JsonUtil.parseObjects(s, FindNoteDetailRespVO.class);
        if(Objects.isNull(findNoteDetailRespVO))
        {
            String key = RedisKeyConstants.buildNoteDetailKey(noteId);
            s = redisTemplate.opsForValue().get(key);
            findNoteDetailRespVO = JsonUtil.parseObjects(s,FindNoteDetailRespVO.class);
            if(Objects.isNull(findNoteDetailRespVO))
            {
                int count = noteDOMapper.selectCountByNoteId(noteId);
                if(count == 0) throw new BizException(ResponseCodeEnum.NOTE_NOT_FOUND);
                //数据库存在，更新一下缓存
                taskExecutor.submit(()->{
                    findNoteDetailById(FindNoteDetailReqVO.builder().id(noteId).build());
                });
                return noteDOMapper.selectCreatorIdByNoteId(noteId);
            }
            return findNoteDetailRespVO.getCreatorId();
        }



        return findNoteDetailRespVO.getCreatorId();
    }


    private void checkNoteExist(Long noteId) {

        //先查本地缓存
        String noteStr = LOCAL_CACHE.getIfPresent(noteId);
        FindNoteDetailRespVO findNoteDetailRespVO = JsonUtil.parseObjects(noteStr,FindNoteDetailRespVO.class);
        if(Objects.nonNull(findNoteDetailRespVO))
        {
            return;
        }
        //没有查redis
        String key = RedisKeyConstants.buildNoteDetailKey(noteId);
        noteStr = redisTemplate.opsForValue().get(key);
        findNoteDetailRespVO = JsonUtil.parseObjects(noteStr,FindNoteDetailRespVO.class);
        if(Objects.nonNull(findNoteDetailRespVO))
        {
            return;
        }
        //没有再查数据库
        int c = noteDOMapper.selectCountByNoteId(noteId);
        if(c>0)
        {
            //数据库存在则异步同步一下redis缓存：
            taskExecutor.submit(()->{
                findNoteDetailById(FindNoteDetailReqVO.builder().id(noteId).build());
            });
            return;
        }

        //数据库还没有就抛异常
        throw new BizException(ResponseCodeEnum.NOTE_NOT_FOUND);
    }

    @Override
    public Response<?> unlikeNote(UnlikeNoteReqVO unlikeNoteReqVO)
    {
        Long noteId = unlikeNoteReqVO.getId();
        Long userId = LoginUserContextHolder.getUserId();
        //检查笔记是否存在
        Long creatorId = checkNoteExistAndGetCreatorId(noteId);

        DefaultRedisScript<Long> script = new DefaultRedisScript<>();
        script.setResultType(Long.class);
        script.setScriptSource(new ResourceScriptSource(new ClassPathResource("lua/bloom_note_unlike_check.lua")));
        String bloomkey = RedisKeyConstants.buildBloomUserNoteLikeListKey(userId);
        //检查笔记是否被点赞过
        //查bloom

        Long result = redisTemplate.execute(script, Collections.singletonList(bloomkey), noteId);
        NoteUnlikeLuaResultEnum resultEnum = NoteUnlikeLuaResultEnum.valueOf(result);
        Preconditions.checkArgument(Objects.nonNull(resultEnum),"错误的Lua返回值类型");
        switch (resultEnum) {
            case NOT_EXIST -> {//这里会导致这一篇笔记的bloom的数据与实际点赞情况不一致，以后操作这个笔记会走到rediszSet去校验
                //异步重建bloom
                taskExecutor.submit(()->{
                    long es = RandomUtil.randomInt(60*24*60)+60*24*60;
                    batchAddNoteLike2BloomAndExpire(userId,es,bloomkey);
                });
                //如果bloom不存在,就查库
                int count = noteLikeDOMapper.selectCountUserLikeNote(userId,noteId);
                //数据库不存在已点赞的记录，返回未点赞
                if(count == 0)
                {
                    throw new BizException(ResponseCodeEnum.NOTE_NOT_LIKED);
                }

                break;
            }
            case NOTE_NOT_LIKED -> {
                //如果判断没有 那就是没有 抛异常
                throw new BizException(ResponseCodeEnum.NOTE_NOT_LIKED);
            }
            case NOTE_LIKED -> {
                //可能误判，但是概率低，放给数据库处理好了
            }
        }
        //同步redis ZSet缓存
        String zSetKey = RedisKeyConstants.buildUserNoteLikesKey(userId);
        redisTemplate.opsForZSet().remove(zSetKey,noteId);

        //MQ异步落库

        LikeAndUnLikeNoteMqDTO dto = LikeAndUnLikeNoteMqDTO
                .builder()
                .type(LikeUnlikeTypeEnum.UNLIKE.getCode())
                .createTime(LocalDateTime.now())
                .userId(userId)
                .noteId(noteId)
                .noteCreatorId(creatorId)
                .build();

        Message<String> message = MessageBuilder.withPayload(JsonUtil.toJsonString(dto)).build();
        String destination = MQConstants.TOPIC_LIKE_OR_UNLIKE + ":" + MQConstants.TAG_UNLIKE;
        rocketMQTemplate.asyncSend(destination, message, new SendCallback() {
            @Override
            public void onSuccess(SendResult sendResult) {
                log.info("==> 【笔记取消点赞】MQ 发送成功，SendResult: {}", sendResult);
            }

            @Override
            public void onException(Throwable throwable) {
                log.error("==> 【笔记取消点赞】MQ 发送异常: ", throwable);
            }
        });

        return Response.success();
    }

    @Override
    public Response<?> collectNote(CollectNoteReqVO collectNoteReqVO) {

        Long userId = LoginUserContextHolder.getUserId();
        Long noteId = collectNoteReqVO.getId();

//        checkNoteExist(noteId);
        Long creatorId = checkNoteExistAndGetCreatorId(noteId);
        String bloomKey = RedisKeyConstants.buildBloomUserNoteCollectListKey(userId);
        DefaultRedisScript<Long> script = new DefaultRedisScript<>();
        script.setScriptSource(new ResourceScriptSource
                (new ClassPathResource("lua/bloom_note_collect_check.lua")));
        script.setResultType(Long.class);

        Long result = redisTemplate.execute(script, Collections.singletonList(bloomKey), noteId);

        NoteCollectLuaResultEnum resultEnum = NoteCollectLuaResultEnum.valueOf(result);
        Preconditions.checkArgument(Objects.nonNull(resultEnum),"错误的Lua枚举类型");
        String zSetKey = RedisKeyConstants.buildUserNoteCollectZSetKey(userId);
        //判断目标笔记是否被收藏过
        switch (resultEnum) {
            case NOT_EXIST -> {
                //查库
                int count = noteCollectionDOMapper.selectCountByUserIdAndNoteId(userId,noteId);
                taskExecutor.submit(()->{
                    buildNoteCollectBloom(userId);
                });
                if(count>0)
                {
                    //异步重建布隆过滤器
                    throw new BizException(ResponseCodeEnum.NOTE_ALREADY_COLLECTED);
                }
                //重建布隆
//                buildNoteCollectBloom(userId);
                break;
            }
            case NOTE_COLLECTED -> {
                //进一步确认误判
                Double score = redisTemplate.opsForZSet().score(zSetKey,noteId);
                if(Objects.nonNull(score))
                {
                    throw new BizException(ResponseCodeEnum.NOTE_ALREADY_COLLECTED);
                }
                int count = noteCollectionDOMapper.selectCountByUserIdAndNoteId(userId,noteId);
                if(count>0)
                {
                    // 数据库里面有收藏记录，而 Redis 中 ZSet 已过期被删除的话，需要重新异步初始化 ZSet
                    taskExecutor.submit(()->{
                        buildNoteCollectZSet(userId,null,null);
                    });
                    throw new BizException(ResponseCodeEnum.NOTE_ALREADY_COLLECTED);
                }

            }
        }
        

        //将收藏数据加入用户的rediszset

        //调用脚本将数据添加入ZSET
        LocalDateTime now = LocalDateTime.now();
        script.setScriptSource(new ResourceScriptSource(new ClassPathResource("lua/note_collect_check_and_update.lua")));
        script.setResultType(Long.class);
        result = redisTemplate.execute(script, Collections.singletonList(zSetKey), noteId, DateUtil.LocalDateTime2Timestamp(now));
        if(Objects.equals(result,NoteCollectLuaResultEnum.NOT_EXIST.getCode()))
        {
            //说明没有zset,需要重建
            buildNoteCollectZSet(userId,noteId,now);
        }


        //发送MQ异步入库

        CollectUnCollectNoteMqDTO dto = CollectUnCollectNoteMqDTO
                .builder()
                .noteId(noteId)
                .userId(userId)
                .status(CollectUncollectTypeEnum.COLLECT.getCode())
                .createTime(now)
                .noteCreatorId(creatorId)
                .build();
        Message<String> message = MessageBuilder.withPayload(JsonUtil.toJsonString(dto)).build();
        String destination = MQConstants.TOPIC_COLLECT_OR_UNCOLLECT+":"+ MQConstants.TAG_COLLECT;
        rocketMQTemplate.asyncSend(destination, message, new SendCallback() {
            @Override
            public void onSuccess(SendResult sendResult) {
                log.info("==> 【笔记收藏】MQ 发送成功，SendResult: {}", sendResult);
            }

            @Override
            public void onException(Throwable throwable) {
                log.error("==> 【笔记收藏】MQ 发送异常: ", throwable);
            }
        });

        return Response.success();
    }

//    private void buildNoteCollectZSet(Long userId) {
//
//        String zsetKey = RedisKeyConstants.buildUserNoteCollectZSetKey(userId);
//        boolean has = redisTemplate.hasKey(zsetKey);
//        if(has) return;
//        List<NoteCollectionDO> noteCollectionDOS = noteCollectionDOMapper.selectCollectedByUserIdAndLimit(userId, 300);
//
//        List<Object> luaArgs = new ArrayList<>();
//        for (NoteCollectionDO n : noteCollectionDOS) {
//            luaArgs.add(DateUtil.LocalDateTime2Timestamp(n.getCreateTime()));
//            luaArgs.add(n.getNoteId());
//        }
//        luaArgs.add(RandomUtil.randomInt(60*60*24)+60*60*24);
//        DefaultRedisScript<Long> script2 = new DefaultRedisScript<>();
//        script2.setScriptSource(new ResourceScriptSource(new ClassPathResource("/lua/batch_add_note_collect_zset_and_expire.lua")));
//        script2.setResultType(Long.class);
//        redisTemplate.execute(script2, Collections.singletonList(zsetKey), luaArgs.toArray());
//    }

    private void buildNoteCollectZSet(Long userId,Long noteId,LocalDateTime now) {

        String zsetKey = RedisKeyConstants.buildUserNoteCollectZSetKey(userId);
        boolean has = redisTemplate.hasKey(zsetKey);
        if(has) return;
        List<NoteCollectionDO> noteCollectionDOS = noteCollectionDOMapper.selectCollectedByUserIdAndLimit(userId, 300);

        List<Object> luaArgs = new ArrayList<>();
        for (NoteCollectionDO n : noteCollectionDOS) {
            luaArgs.add(DateUtil.LocalDateTime2Timestamp(n.getCreateTime()));
            luaArgs.add(n.getNoteId());
        }
        if(Objects.nonNull(noteId) && Objects.nonNull(now)) {
            luaArgs.add(DateUtil.LocalDateTime2Timestamp(now));
            luaArgs.add(noteId);
        }

        luaArgs.add(RandomUtil.randomInt(60*60*24)+60*60*24);
        DefaultRedisScript<Long> script2 = new DefaultRedisScript<>();
        script2.setScriptSource(new ResourceScriptSource(new ClassPathResource("/lua/batch_add_note_collect_zset_and_expire.lua")));
        script2.setResultType(Long.class);
        redisTemplate.execute(script2, Collections.singletonList(zsetKey), luaArgs.toArray());
    }



    private void buildNoteCollectBloom(Long userId) {
        String bloomKey = RedisKeyConstants.buildBloomUserNoteCollectListKey(userId);

        List<Long> l = noteCollectionDOMapper.selectNoteIdsByUserId(userId);
        try {
            if(Objects.nonNull(l))
            {
                DefaultRedisScript<Long> script = new DefaultRedisScript<>();
                script.setScriptSource(new ResourceScriptSource(
                        new ClassPathResource("/lua/bloom_batch_add_note_collect_and_expire.lua")));
                script.setResultType(Long.class);
                List<Object> luaArgs = new ArrayList<>(l);
                luaArgs.add(RandomUtil.randomInt(60*60*24)+60*60*24);

                redisTemplate.execute(script,Collections.singletonList(bloomKey),luaArgs.toArray());
            }
        } catch (Exception e) {
            log.error("## 异步初始化【笔记收藏】布隆过滤器异常: ", e);
        }


    }

    public Response<?> unCollect(UnCollectNoteVO unCollectNoteVO)
    {
        Long noteId = unCollectNoteVO.getId();
        Long userId = LoginUserContextHolder.getUserId();
        Long creatorId = checkNoteExistAndGetCreatorId(noteId);

        String bloomKey = RedisKeyConstants.buildBloomUserNoteCollectListKey(userId);
        DefaultRedisScript<Long> script = new DefaultRedisScript<>();
        // Lua 脚本路径
        script.setScriptSource(new ResourceScriptSource(new ClassPathResource("/lua/bloom_note_uncollect_check.lua")));
        // 返回值类型
        script.setResultType(Long.class);
        Long result = redisTemplate.execute(script, Collections.singletonList(bloomKey), noteId);
        NoteUnCollectLuaResultEnum resultEnum = NoteUnCollectLuaResultEnum.valueOf(result);
        Preconditions.checkArgument(Objects.nonNull(resultEnum),"Lua返回值错误！");
        switch (resultEnum) {
            case NOT_EXIST -> {
                //bloom不存在，异步重建bloom
                taskExecutor.submit(()->{
                    buildNoteCollectBloom(userId);
                });
                int count = noteCollectionDOMapper.selectNoteIsCollected(userId,noteId);
                if(count == 0) throw new BizException(ResponseCodeEnum.NOTE_NOT_COLLECTED);
            }
            case NOTE_NOT_COLLECTED -> {
                throw new BizException(ResponseCodeEnum.NOTE_NOT_COLLECTED);
            }
            case NOTE_COLLECTED -> {
                //误判概率低，不处理
            }

        }
        //从zset中去除相应收藏记录
        String userNoteCollectZSetKey = RedisKeyConstants.buildUserNoteCollectZSetKey(userId);

        redisTemplate.opsForZSet().remove(userNoteCollectZSetKey, noteId);

        //发送MQ异步写库
        CollectUnCollectNoteMqDTO dto = CollectUnCollectNoteMqDTO
                .builder()
                .createTime(LocalDateTime.now())
                .userId(userId)
                .noteId(noteId)
                .status(CollectUncollectTypeEnum.UNCOLLECT.getCode())
                .noteCreatorId(creatorId)
                .build();
        String destination = MQConstants.TOPIC_COLLECT_OR_UNCOLLECT+":"+MQConstants.TAG_UnCollect;
        Message<String> message = MessageBuilder.withPayload(JsonUtil.toJsonString(dto)).build();
        rocketMQTemplate.asyncSend(destination, message, new SendCallback() {
            @Override
            public void onSuccess(SendResult sendResult) {
                log.info("==> 【笔记取消收藏】MQ 发送成功，SendResult: {}", sendResult);
            }

            @Override
            public void onException(Throwable throwable) {
                log.error("==> 【笔记取消收藏】MQ 发送异常: ", throwable);
            }
        });


        return Response.success();
    }
}
