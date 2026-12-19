local key = KEYS[1]
local followUserId = ARGV[1]
local timeStamp = ARGV[2]

--使用EXIST检查zset是否存在，不存在返回-1
local exist = redis.call('EXISTS',key)
if exist == 0 then
    return -1
end
--校验关注的人是否达到上限（1000）
local size = redis.call('ZCARD',key)
if size >= 1000 then
    return -2
end
--校验用户目标是否已经关注
if redis.call('ZSCORE',key,followUserId) then
    return -3
end

--全部校验完后,ZADD添加关注关系
redis.call('ZADD',key,timeStamp,followUserId)

return 0