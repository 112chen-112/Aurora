local bloomKey = KEYS[1]
local noteId = ARGV[1]


local exist = redis.call('EXISTS',bloomKey)
if exist == 0 then
    return -1
end



local isLike = redis.call('BF.EXISTS',bloomKey,noteId)
if isLike == 1 then
    return 1
end


redis.call('BF.ADD',bloomKey,noteId)
return 0;
