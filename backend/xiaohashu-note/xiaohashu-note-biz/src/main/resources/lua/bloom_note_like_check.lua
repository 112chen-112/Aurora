local bloomKey = KEYS[1]
local noteId = ARGV[1]

--检查布隆过滤器是否存在 不存在返回-1
local exist = redis.call('EXISTS',bloomKey)
if exist == 0 then
    return -1
end

--校验笔记是否被点赞过 点赞过返回1

local isLike = redis.call('BF.EXISTS',bloomKey,noteId)
if isLike == 1 then
    return 1
end

--未点赞返回0
redis.call('BF.ADD',bloomKey,noteId)
return 0;
