local key = KEYS[1] -- zsetKey
local fansUserId = ARGV[1] -- 粉丝Id
local timeStamp = ARGV[2] --时间戳

local exist = redis.call('EXISTS',key)
if exist == 0 then
    return -1
end

local size = redis.call('ZCARD',key)
if size>=5000 then
    redis.call('ZPOPMIN',key) --弹掉时间戳最小的
end
redis.call('ZADD',key,timeStamp,fansUserId)
return 0