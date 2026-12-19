local bloomKey = KEYS[1]
local userId = ARGV[1]

local exist = redis.call('EXISTS',bloomKey)
if exist == 0 then
    redis.call('BF.ADD',bloomKey,'')
    redis.call('EXPIRE',bloomKey,20*60*60)
end
return redis.call('BF.EXISTS',bloomKey,userId)