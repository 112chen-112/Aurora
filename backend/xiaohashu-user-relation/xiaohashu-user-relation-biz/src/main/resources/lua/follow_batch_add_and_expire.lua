local key = KEYS[1]
local zaddArgs = {}

for i = 1,#ARGV - 1,2 do
    table.insert(zaddArgs,ARGV[i]) -- timeStamp
    table.insert(zaddArgs,ARGV[i+1]) -- fuid

end

redis.call('ZADD',key,unpack(zaddArgs))
redis.call('EXPIRE',key,ARGV[#ARGV]) --设置过期时间，最后一个参数是过期时间

return 0