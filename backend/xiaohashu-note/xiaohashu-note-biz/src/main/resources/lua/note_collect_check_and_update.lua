local key = KEYS[1] -- Redis Key
local noteId = ARGV[1] -- 笔记ID
local timestamp = ARGV[2] -- 时间戳

local exist = redis.call('EXISTS',key)
if exist == 0 then
    return -1
end

local size = redis.call('ZCARD',key)
if size >= 300 then
    redis.call('ZPOPMIN',key)
end

redis.call("ZADD",key,timestamp,noteId)

return 0