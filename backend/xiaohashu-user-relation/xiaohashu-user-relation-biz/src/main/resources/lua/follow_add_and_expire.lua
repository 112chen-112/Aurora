local key = KEYS[1]
local followUserId = ARGV[1]
local timeStamp = ARGV[2]
local expireSec = ARGV[3]
--添加关注关系
redis.call('ZADD',key,timeStamp,followUserId)
--设置过期时间
redis.call('EXPIRE',key,expireSec)
return 0;