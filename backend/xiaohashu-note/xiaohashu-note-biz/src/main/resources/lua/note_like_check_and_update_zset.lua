--一样的，对于zset的操作必须先检查是否存在，不存在应当先建立zset
local key = KEYS[1]
local noteId = ARGV[1]
local timeStamp = ARGV[2]

local exist = redis.call('EXISTS',key)
if exist == 0 then
    return -1
end

local size = redis.call('ZCARD',key)
if size>=100 then
    redis.call('ZPOPMIN',key)
end

redis.call('ZADD',key,timeStamp,noteId);
return 0
